# iOS 构建说明

> 契约以 `../docs/contract.md` 为准，呈现层行为与自签限制见 `../docs/ios.md`。本文件只说怎么把 IPA 造出来。签名、CI 与 Release 产物口径的唯一来源是 [../docs/release.md](../docs/release.md)。

## 1. 前置工具

| 组件 | 版本 | 说明 |
| --- | --- | --- |
| macOS + Xcode | 近期稳定版（CI 用 `macos-latest` 自带 Xcode） | `gomobile bind -target=ios` 必须在 macOS 上跑 |
| Go | 与 `../go.mod` 一致 | |
| `gomobile` / `gobind` | 与 `go.mod` 里的 `golang.org/x/mobile` 同版本 | 脚本会自动安装缺失的二进制 |
| XcodeGen | 近期版本（`brew install xcodegen`） | 由 `project.yml` 生成 `Kemaolife.xcodeproj` |

```bash
go install golang.org/x/mobile/cmd/gomobile@"$(go list -m -f '{{.Version}}' golang.org/x/mobile)"
go install golang.org/x/mobile/cmd/gobind@"$(go list -m -f '{{.Version}}' golang.org/x/mobile)"
```

## 2. 生成 XCFramework

```bash
# 仓库根目录
./ios/scripts/bind.sh
```

产出 `ios/Frameworks/Kemaolife.xcframework`（构建产物，不入仓，每次执行 `bind.sh` 都会先删除旧目录再重编）。Swift 调用 `KemaolifeInit` / `KemaolifeCall`。

## 3. 构建 IPA

```bash
./ios/scripts/build-ipa.sh
```

脚本依次执行：

1. 读取 `internal/version/version.go` 的 `Version`（或环境变量 `VERSION` / `VERSION_CODE`），调用 `python3 ios/scripts/sync-version.py` 对齐 Android / iOS 版本字段；
2. 调 `./ios/scripts/bind.sh` **强制重编** `Kemaolife.xcframework`（不会复用本地旧框架）；
3. 生成 AppIcon，`cd ios && xcodegen generate` 重新生成 `Kemaolife.xcodeproj`；
4. `xcodebuild` 以 Release、`generic/platform=iOS`、`CODE_SIGNING_ALLOWED=NO` 构建；
5. 用 `packaging/make_zip.py` 打出 `dist/kemaolife-mobile_<版本>_ios.ipa`（含 `Payload/Kemaolife.app` 与嵌入的 Widget 扩展 / XCFramework slice，不含 `__MACOSX` 或 `._` 资源叉）。

仓库直接运行 `python3 ios/scripts/sync-version.py --check` 可检查版本字段是否与 `internal/version.Version` 一致（CI 与 `release.yml` 都会跑）。

### 关于 `ios/Kemaolife.xcodeproj` 是否入库

`Kemaolife.xcodeproj` **已入库**，方便不装 XcodeGen 的人直接用 Xcode 打开工程；它的真源仍是 `project.yml`。修改了 target / 文件引用 / 构建设置后应运行 `cd ios && xcodegen generate` 并一并提交更新后的 `project.pbxproj`；版本字段不要手改，由 `sync-version.py` 维护，`build-ipa.sh` 也会在每次构建时重新生成工程并传入版本参数。

### 模拟器调试

```bash
./ios/scripts/bind.sh
cd ios && xcodegen generate
xcodebuild -project Kemaolife.xcodeproj -scheme Kemaolife \
  -destination 'platform=iOS Simulator,name=iPhone 16' \
  -configuration Debug build
```

（模拟器名称以本机 `xcrun simctl list devices available` 列出的机型为准。）

## 4. 安装与 CI 验证

- 产出的是**未签名 IPA**：不能不经签名直接装到 iPhone，安装方式与 App Group / NFC / 小组件在自签下的限制见 [../docs/ios.md](../docs/ios.md)  §8「安装与自签说明」。
- **PR CI**：`.github/workflows/ci.yml` 在 Linux 上跑 `GOOS=ios GOARCH=arm64 CGO_ENABLED=0 go build ./cmd/kemaolife-mobile` 做快速交叉编译检查，并跑脚本 `shellcheck` 与版本 `--check`；它**不跑** `gomobile bind` 与 Xcode 编译。
- **Release CI**：`.github/workflows/release.yml` 的 `macos` job 在 `macos-latest` 上完整执行 `build-ipa.sh`，用 `PlistBuddy` 核对包版本并校验 IPA 结构后随 Release 发布。

## 5. 时区

与 Android 相同：Swift 在 `Init` 时传入 `timeZone` 与 `timeZoneOffsetSeconds`，Go 门面已内嵌 `time/tzdata`。
