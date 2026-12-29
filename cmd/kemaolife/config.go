package main

import (
	"bufio"
	"context"
	"fmt"
	"io"
	"os"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core/electricity"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/platform"
)

// stdin 在测试里被替换，避免直接依赖终端。
var stdin io.Reader = os.Stdin

// cmdConfig 实现 config init / set / show（docs/contract.md §2）。
func cmdConfig(ctx context.Context, opts options, rt *session, args []string) error {
	_ = ctx // 配置操作不联网，保留签名与其它子命令一致
	if len(args) == 0 {
		return model.NewError(model.CodeInvalidArgument,
			"config 需要子命令：init、set、show")
	}
	switch args[0] {
	case "init":
		return configInit(opts, rt)
	case "set":
		return configSet(opts, rt, args[1:])
	case "show":
		return configShow(opts, rt)
	}
	return model.NewError(model.CodeInvalidArgument,
		"未知 config 子命令 "+quote(args[0])+"，可用：init、set、show")
}

// configInitSchema 是 --json 模式下 config init 的 data（学号与密码恒脱敏）。
type configInitSchema struct {
	StudentID   string `json:"studentId"`
	EduPassword string `json:"eduPassword"`
	ConfigPath  string `json:"configPath"`
}

// configInit 录入学号与教务密码。
//
// 密码不经命令行参数（会进 shell history / ps），只从 stdin 读；
// stdin 是终端时关闭回显（关不掉时会警告）；两者都不写日志。
func configInit(opts options, rt *session) error {
	// 交互提示只在人类使用时打印；管道喂入时不污染 stdout（agent 固定带 --json）。
	// 判据要同时满足「stdin 是终端」与「stdin 没被替换」，否则测试 / 自动化会看到提示语。
	interactive := stdinIsTerminal()

	// 注意：两次读取必须共用同一个 bufio.Reader。每次新建 reader 会把
	// 下一次的输入提前缓冲进丢掉的那个 reader 里，导致「密码读不到」。
	reader := bufio.NewReader(stdin)

	if interactive {
		writePrompt("学号: ")
	}
	studentID, err := readLine(reader)
	if err != nil {
		return model.WrapError(model.CodeInvalidArgument, "读取学号失败", err)
	}
	studentID = strings.TrimSpace(studentID)
	if studentID == "" {
		return model.NewError(model.CodeInvalidArgument, "学号不能为空")
	}

	if interactive {
		// 不承诺「不回显」：platform.ReadSecret 在关闭回显失败时会明确警告并继续读。
		writePrompt("教务密码: ")
	}
	password, err := platform.ReadSecret(reader, interactive)
	if interactive {
		writePrompt("\n")
	}
	if err != nil {
		return model.WrapError(model.CodeInvalidArgument, "读取密码失败", err)
	}
	if password == "" {
		return model.NewError(model.CodeInvalidArgument, "教务密码不能为空")
	}

	cfg, err := app.LoadConfig(rt.deps)
	if err != nil {
		return err
	}
	cfg.StudentID = studentID
	cfg.EduPassword = password
	if err := app.SaveConfig(rt.deps, cfg); err != nil {
		return err
	}
	if err := app.ClearElectricitySession(rt.deps); err != nil {
		return err
	}

	data := configInitSchema{
		StudentID:   app.MaskSecret(studentID),
		EduPassword: app.MaskSecret(password),
		ConfigPath:  rt.configPath,
	}
	return envelope(opts, model.Envelope{
		OK:   true,
		Data: data,
		TS:   formatNow(rt),
	}, func() {
		writeStdout("配置已保存（权限 0600）: " + rt.configPath + "\n")
		if cfg.CustomerCode == "" && rt.deps.DefaultCustomerCode == "" {
			writeStdout("提示：尚未设置学校代码，电费查询前请执行 kemaolife config set customercode <学校代码>\n")
		}
	})
}

// configSet 支持：
//   - customercode <学校代码>
//   - electricity-provider <wanxiao|qydkcz>
//   - electricity-room <房间号>
//   - electricity-wechat-id <链接|openId|wechatUserId>（不传参数则交互输入）
//   - electricity-account（交互录入独立电费学号与密码，或留空恢复继承教务）
func configSet(opts options, rt *session, args []string) error {
	if len(args) == 0 {
		return model.NewError(model.CodeInvalidArgument,
			"config set 需要字段名，目前支持：customercode、electricity-provider、electricity-room、electricity-wechat-id、electricity-account")
	}
	switch args[0] {
	case "customercode":
		return configSetCustomerCode(opts, rt, args[1:])
	case "electricity-provider":
		return configSetElectricityProvider(opts, rt, args[1:])
	case "electricity-room":
		return configSetElectricityRoom(opts, rt, args[1:])
	case "electricity-wechat-id":
		return configSetElectricityWechatID(opts, rt, args[1:])
	case "electricity-account":
		return configSetElectricityAccount(opts, rt, args[1:])
	}
	return model.NewError(model.CodeInvalidArgument,
		"不支持修改字段 "+quote(args[0])+"，目前支持：customercode、electricity-provider、electricity-room、electricity-wechat-id、electricity-account")
}

func configSetCustomerCode(opts options, rt *session, args []string) error {
	if len(args) < 1 {
		return model.NewError(model.CodeInvalidArgument,
			"缺少取值：kemaolife config set customercode <学校代码>")
	}
	value := strings.TrimSpace(args[0])
	if value == "" {
		return model.NewError(model.CodeInvalidArgument, "学校代码不能为空")
	}

	cfg, err := app.LoadConfig(rt.deps)
	if err != nil {
		return err
	}
	cfg.CustomerCode = value
	if err := app.SaveConfig(rt.deps, cfg); err != nil {
		return err
	}

	// 学校代码属敏感配置：对外只报来源，不回显取值（P1 / docs/contract.md §2）。
	data := map[string]string{
		"customerCode":       app.MaskSecret(value),
		"customerCodeSource": app.CustomerCodeSource(rt.deps, cfg),
	}
	return envelope(opts, model.Envelope{OK: true, Data: data, TS: formatNow(rt)}, func() {
		writeStdout("学校代码已更新（来源 " + data["customerCodeSource"] + "）\n")
	})
}

func configSetElectricityProvider(opts options, rt *session, args []string) error {
	if len(args) < 1 {
		return model.NewError(model.CodeInvalidArgument,
			"缺少取值：kemaolife config set electricity-provider <wanxiao|qydkcz>")
	}
	value := strings.ToLower(strings.TrimSpace(args[0]))
	if value != model.ElectricityProviderWanxiao && value != model.ElectricityProviderQydkcz {
		return model.NewError(model.CodeInvalidArgument,
			"电费楼栋体系取值无效："+quote(args[0])+"，仅支持 wanxiao、qydkcz")
	}

	cfg, err := app.LoadConfig(rt.deps)
	if err != nil {
		return err
	}
	cfg.ElectricityProvider = value
	if err := app.SaveConfig(rt.deps, cfg); err != nil {
		return err
	}
	if err := app.ClearElectricitySession(rt.deps); err != nil {
		return err
	}

	data := map[string]string{
		"electricityProvider": value,
	}
	return envelope(opts, model.Envelope{OK: true, Data: data, TS: formatNow(rt)}, func() {
		writeStdout("电费楼栋体系已更新为 " + value + "\n")
	})
}

func configSetElectricityRoom(opts options, rt *session, args []string) error {
	if len(args) < 1 {
		return model.NewError(model.CodeInvalidArgument,
			"缺少取值：kemaolife config set electricity-room <房间号>")
	}
	value := strings.TrimSpace(args[0])
	if value == "" {
		return model.NewError(model.CodeInvalidArgument, "宿舍房间号不能为空")
	}

	cfg, err := app.LoadConfig(rt.deps)
	if err != nil {
		return err
	}
	cfg.ElectricityRoom = value
	if err := app.SaveConfig(rt.deps, cfg); err != nil {
		return err
	}

	// 宿舍房间号恒脱敏，不回显取值（P1 / docs/contract.md §2）。
	data := map[string]string{
		"electricityRoom": app.MaskSecret(value),
	}
	return envelope(opts, model.Envelope{OK: true, Data: data, TS: formatNow(rt)}, func() {
		writeStdout("宿舍房间号已更新（" + data["electricityRoom"] + "）\n")
	})
}

// configSetElectricityAccount 交互录入独立电费学号与密码；直接留空恢复继承教务账号与密码。
// 密码绝不经命令行参数传入，终端下复用 platform.ReadSecret 关闭回显。
func configSetElectricityAccount(opts options, rt *session, args []string) error {
	if len(args) > 0 {
		return model.NewError(model.CodeInvalidArgument,
			"electricity-account 不接受命令行参数（密码不得经命令行传入），请直接执行 kemaolife config set electricity-account 交互录入")
	}

	cfg, err := app.LoadConfig(rt.deps)
	if err != nil {
		return err
	}

	interactive := stdinIsTerminal()
	reader := bufio.NewReader(stdin)

	if interactive {
		writePrompt("独立电费学号（直接留空恢复继承教务账号与密码）: ")
	}
	studentID, err := readLine(reader)
	if err != nil {
		return model.WrapError(model.CodeInvalidArgument, "读取独立电费学号失败", err)
	}
	studentID = strings.TrimSpace(studentID)

	if studentID == "" {
		cfg.ElectricitySeparateAuth = false
		cfg.ElectricityStudentID = ""
		cfg.ElectricityPassword = ""
	} else {
		if interactive {
			writePrompt("独立电费密码: ")
		}
		password, err := platform.ReadSecret(reader, interactive)
		if interactive {
			writePrompt("\n")
		}
		if err != nil {
			return model.WrapError(model.CodeInvalidArgument, "读取独立电费密码失败", err)
		}
		if cfg.NormalizedElectricityProvider() == model.ElectricityProviderQydkcz && password == "" {
			return model.NewError(model.CodeInvalidArgument, "7–10 栋（qydkcz）模式下独立电费密码不能为空")
		}
		cfg.ElectricitySeparateAuth = true
		cfg.ElectricityStudentID = studentID
		cfg.ElectricityPassword = password
	}

	if err := app.SaveConfig(rt.deps, cfg); err != nil {
		return err
	}
	if err := app.ClearElectricitySession(rt.deps); err != nil {
		return err
	}

	accountSource := electricityAccountSource(cfg)
	data := map[string]string{
		"electricityAccountSource": accountSource,
	}
	return envelope(opts, model.Envelope{OK: true, Data: data, TS: formatNow(rt)}, func() {
		if accountSource == "inherit" {
			writeStdout("电费账号已恢复继承教务账号与密码\n")
		} else {
			writeStdout("独立电费账号已更新（学号与密码恒脱敏）\n")
		}
	})
}

// configSetElectricityWechatID 配置 7–10 栋微信电费凭证（链接 / openId / wechatUserId）。
// 支持带参或交互录入；输出恒脱敏，保存后清理旧的网关会话与微信身份缓存。
func configSetElectricityWechatID(opts options, rt *session, args []string) error {
	if len(args) > 1 {
		return model.NewError(model.CodeInvalidArgument,
			"electricity-wechat-id 只接受一个取值：kemaolife config set electricity-wechat-id <链接|openId|wechatUserId>")
	}

	var value string
	if len(args) == 1 {
		value = strings.TrimSpace(args[0])
	} else {
		interactive := stdinIsTerminal()
		reader := bufio.NewReader(stdin)
		if interactive {
			writePrompt("微信电费凭证（链接 / openId / wechatUserId）: ")
		} else {
			fmt.Fprintln(stderr, "请输入微信电费凭证（链接 / openId / wechatUserId）:")
		}
		input, err := platform.ReadSecret(reader, interactive)
		if interactive {
			writePrompt("\n")
		}
		if err != nil {
			return model.WrapError(model.CodeInvalidArgument, "读取微信电费凭证失败", err)
		}
		value = strings.TrimSpace(input)
	}
	if value == "" {
		return model.NewError(model.CodeInvalidArgument, "微信电费凭证不能为空")
	}

	cfg, err := app.LoadConfig(rt.deps)
	if err != nil {
		return err
	}
	cfg.ElectricityWechatID = value
	// 链接里的 meterId 仅补全未填的房间号，绝不覆盖用户已填写的值。
	if strings.TrimSpace(cfg.ElectricityRoom) == "" {
		if _, _, meterID := electricity.ParseWechatCredential(value); meterID != "" {
			cfg.ElectricityRoom = meterID
		}
	}
	if err := app.SaveConfig(rt.deps, cfg); err != nil {
		return err
	}
	if err := app.ClearElectricitySession(rt.deps); err != nil {
		return err
	}

	// 微信电费凭证恒脱敏，不回显链接或密文（P1 / docs/contract.md §2）。
	data := map[string]string{
		"electricityWechatId": app.MaskSecret(value),
	}
	return envelope(opts, model.Envelope{OK: true, Data: data, TS: formatNow(rt)}, func() {
		writeStdout("微信电费凭证已更新（" + data["electricityWechatId"] + "）\n")
	})
}

func electricityAccountSource(cfg model.Config) string {
	if cfg.ElectricityUsesSeparateAuth() {
		return "custom"
	}
	return "inherit"
}

// configShowSchema 是 config show 的 data（docs/contract.md §2）。
type configShowSchema struct {
	StudentID                string `json:"studentId"`
	EduPassword              string `json:"eduPassword"`
	CustomerCode             string `json:"customerCode"`
	CustomerCodeSource       string `json:"customerCodeSource"`
	ElectricityProvider      string `json:"electricityProvider"`
	ElectricityAccountSource string `json:"electricityAccountSource"`
	ElectricityRoom          string `json:"electricityRoom"`
	ElectricityWechatID      string `json:"electricityWechatId"`
	ConfigPath               string `json:"configPath"`
}

// configShow 展示配置状态；学号、密码、学校代码与宿舍房间号恒脱敏（恒 ****），微信电费凭证非空时脱敏。
func configShow(opts options, rt *session) error {
	cfg, err := app.LoadConfig(rt.deps)
	if err != nil {
		return err
	}
	source := app.CustomerCodeSource(rt.deps, cfg)
	provider := cfg.NormalizedElectricityProvider()
	accountSource := electricityAccountSource(cfg)

	data := configShowSchema{
		StudentID:                app.MaskSecret(cfg.StudentID),
		EduPassword:              app.MaskSecret(cfg.EduPassword),
		CustomerCode:             app.MaskSecret(cfg.CustomerCode),
		CustomerCodeSource:       source,
		ElectricityProvider:      provider,
		ElectricityAccountSource: accountSource,
		ElectricityRoom:          app.MaskSecret(cfg.ElectricityRoom),
		ConfigPath:               rt.configPath,
	}
	if strings.TrimSpace(cfg.ElectricityWechatID) != "" {
		data.ElectricityWechatID = app.MaskSecret(cfg.ElectricityWechatID)
	}
	return envelope(opts, model.Envelope{OK: true, Data: data, TS: formatNow(rt)}, func() {
		rows := [][]string{
			{"学号", data.StudentID},
			{"教务密码", data.EduPassword},
			{"学校代码", data.CustomerCode + "（来源 " + source + "）"},
			{"电费体系", provider},
			{"电费账号", accountSource},
			{"宿舍房间号", data.ElectricityRoom},
			{"微信电费凭证", data.ElectricityWechatID},
			{"配置文件", data.ConfigPath},
		}
		writeStdout(renderTable([]string{"项", "值"}, rows))
		if cfg.StudentID == "" || cfg.EduPassword == "" {
			writeStdout("\n尚未配置教务账号，请执行 kemaolife config init\n")
		}
		if provider == model.ElectricityProviderQydkcz && strings.TrimSpace(cfg.ElectricityRoom) == "" {
			writeStdout("\n尚未配置 7–10 栋宿舍房间号，请执行 kemaolife config set electricity-room <房间号>\n")
		}
		if provider == model.ElectricityProviderQydkcz && strings.TrimSpace(cfg.ElectricityWechatID) == "" {
			writeStdout("尚未配置 7–10 栋微信电费凭证，请执行 kemaolife config set electricity-wechat-id <链接|openId|wechatUserId>\n")
		}
	})
}

// stdinIsTerminal 判断当前是否在和真人交互。
func stdinIsTerminal() bool {
	if stdin != io.Reader(os.Stdin) {
		return false
	}
	return platform.IsTerminal()
}

// readLine 读一行，容忍裸 \r\n。
func readLine(r *bufio.Reader) (string, error) {
	line, err := r.ReadString('\n')
	if err != nil && err != io.EOF {
		return "", err
	}
	if err == io.EOF && line == "" {
		return "", fmt.Errorf("输入已结束")
	}
	return strings.TrimRight(line, "\r\n"), nil
}

// writePrompt 把交互提示写到 stderr：--json 时 stdout 必须只有信封（docs/contract.md §2）。
func writePrompt(s string) { fmt.Fprint(stderr, s) }

// formatNow 统一信封 ts；命令内部时间一律经 deps.Clock（AGENTS §6）。
func formatNow(rt *session) string {
	return rt.deps.Clock.Now().In(time.Local).Format(time.RFC3339)
}
