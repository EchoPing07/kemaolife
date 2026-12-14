package library

import (
	"context"
	"io"
	"net/http"
	"net/url"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// CoverURL 根据 ISBN 构造封面网关首跳 URL；ISBN 为空时返回空串（不发请求，api-docs/008 §5）。
func CoverURL(isbn string) string {
	return CoverURLWithBase(CoverBase, isbn)
}

// CoverURLWithBase 使用自定义封面网关基地址构造封面首跳 URL（供测试覆盖）。
func CoverURLWithBase(base, isbn string) string {
	trimmed := strings.TrimSpace(isbn)
	if trimmed == "" {
		return ""
	}
	b := strings.TrimSpace(base)
	if b == "" {
		b = CoverBase
	}
	return b + "?isbn=" + url.QueryEscape(trimmed)
}

// IsFallbackCoverLocation 判断封面网关首跳 Location 是否为上游默认占位图（fengmian/index.jpg）或空值。
//
// 命中时客户端不得继续跟随跳转请求明文 cxznlibwx.com，应直接展示原生兜底封面（api-docs/008 §5）。
func IsFallbackCoverLocation(loc string) bool {
	lower := strings.ToLower(strings.TrimSpace(loc))
	if lower == "" {
		return true
	}
	return strings.Contains(lower, FallbackCoverMarker)
}

// ResolveCoverURL 探测封面网关首跳（禁跟随重定向）：存在有效封面时返回目标图片 URL 与 true；
// 命中占位图或无封面时返回 "", false, nil；仅网络错误返回 error。
func ResolveCoverURL(ctx context.Context, noRedirect core.NoRedirectDoer, coverURL string) (string, bool, error) {
	target := strings.TrimSpace(coverURL)
	if target == "" {
		return "", false, nil
	}
	if noRedirect == nil {
		return "", false, model.NewError(model.CodeInvalidArgument, "缺少禁重定向 HTTP 端口")
	}

	req, err := http.NewRequestWithContext(ctx, http.MethodGet, target, nil)
	if err != nil {
		return "", false, model.WrapError(model.CodeInvalidArgument, "封面地址无效", err)
	}
	req.Header.Set("User-Agent", DesktopUserAgent)

	resp, err := noRedirect.DoNoRedirect(req)
	if err != nil {
		return "", false, model.WrapError(model.CodeNetworkDown, "请求封面网关失败", err)
	}
	defer resp.Body.Close()
	_, _ = io.Copy(io.Discard, io.LimitReader(resp.Body, 4096))

	if !isRedirect(resp.StatusCode) {
		return "", false, nil
	}
	loc := strings.TrimSpace(resp.Header.Get("Location"))
	if IsFallbackCoverLocation(loc) {
		return "", false, nil
	}
	resolved, err := req.URL.Parse(loc)
	if err != nil {
		return "", false, nil
	}
	return resolved.String(), true, nil
}

// FetchCover 拉取图书封面字节与 MIME 类型（供 Windows 桌面 UI 直接复用）。
//
// 规则（api-docs/008 §5）：
//   - coverURL 为空时直接返回 nil, "", nil（不发请求）；
//   - 首跳必须经 noRedirect 禁重定向探测，命中 fengmian/index.jpg 立刻返回 nil, "", nil，绝不跟随请求 cxznlibwx.com；
//   - 有效封面地址经 doer 拉取并限制最大 2 MiB，校验为图片类型后返回字节与 Content-Type。
func FetchCover(ctx context.Context, noRedirect core.NoRedirectDoer, doer core.HTTPDoer, coverURL string) ([]byte, string, error) {
	target := strings.TrimSpace(coverURL)
	if target == "" {
		return nil, "", nil
	}
	if noRedirect == nil {
		if nr, ok := doer.(core.NoRedirectDoer); ok {
			noRedirect = nr
		}
	}
	if noRedirect == nil {
		return nil, "", model.NewError(model.CodeInvalidArgument, "缺少禁重定向 HTTP 端口")
	}
	if doer == nil {
		return nil, "", model.NewError(model.CodeInvalidArgument, "缺少 HTTP 端口")
	}

	req, err := http.NewRequestWithContext(ctx, http.MethodGet, target, nil)
	if err != nil {
		return nil, "", model.WrapError(model.CodeInvalidArgument, "封面地址无效", err)
	}
	req.Header.Set("User-Agent", DesktopUserAgent)

	resp, err := noRedirect.DoNoRedirect(req)
	if err != nil {
		return nil, "", model.WrapError(model.CodeNetworkDown, "请求封面网关失败", err)
	}
	if isRedirect(resp.StatusCode) {
		loc := strings.TrimSpace(resp.Header.Get("Location"))
		_, _ = io.Copy(io.Discard, io.LimitReader(resp.Body, 4096))
		_ = resp.Body.Close()

		if IsFallbackCoverLocation(loc) {
			return nil, "", nil
		}
		resolved, err := req.URL.Parse(loc)
		if err != nil {
			return nil, "", nil
		}
		imgReq, err := http.NewRequestWithContext(ctx, http.MethodGet, resolved.String(), nil)
		if err != nil {
			return nil, "", model.WrapError(model.CodeNetworkDown, "构造封面图片请求失败", err)
		}
		imgReq.Header.Set("User-Agent", DesktopUserAgent)

		imgResp, err := doer.Do(imgReq)
		if err != nil {
			return nil, "", model.WrapError(model.CodeNetworkDown, "拉取封面图片失败", err)
		}
		return readCoverBody(imgResp)
	}

	return readCoverBody(resp)
}

func readCoverBody(resp *http.Response) ([]byte, string, error) {
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		_, _ = io.Copy(io.Discard, io.LimitReader(resp.Body, 4096))
		return nil, "", nil
	}
	data, err := io.ReadAll(io.LimitReader(resp.Body, MaxCoverBytes+1))
	if err != nil {
		return nil, "", model.WrapError(model.CodeNetworkDown, "读取封面图片失败", err)
	}
	if len(data) == 0 || len(data) > MaxCoverBytes {
		return nil, "", nil
	}
	detected := http.DetectContentType(data)
	headerCT := strings.ToLower(strings.TrimSpace(resp.Header.Get("Content-Type")))
	if strings.HasPrefix(detected, "image/") {
		return data, detected, nil
	}
	if strings.HasPrefix(headerCT, "image/") && !strings.HasPrefix(detected, "text/") {
		if semi := strings.IndexByte(headerCT, ';'); semi >= 0 {
			headerCT = strings.TrimSpace(headerCT[:semi])
		}
		return data, headerCT, nil
	}
	return nil, "", nil
}
