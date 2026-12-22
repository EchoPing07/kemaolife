package platform

import (
	"fmt"
	"io"
	"net/http"
	"net/http/httptest"
	"testing"
	"time"
)

func TestNewDualStackHTTPDoerHandlesEmptyContentEncodingAndNoRedirect(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case "/empty-ce":
			// 模拟 rump 网关返回空 Content-Encoding 头（api-docs/010 §6.1）。
			w.Header()["Content-Encoding"] = []string{""}
			w.Header().Set("Content-Type", "text/html; charset=utf-8")
			fmt.Fprint(w, "<html><input name=\"signupInputUserName\"></html>")
		case "/redirect":
			http.Redirect(w, r, "/empty-ce", http.StatusFound)
		default:
			http.NotFound(w, r)
		}
	}))
	defer srv.Close()

	doer := NewDualStackHTTPDoer(5 * time.Second)
	defer doer.CloseIdleConnections()

	if !doer.base.DisableCompression {
		t.Error("NewDualStackHTTPDoer 必须开启 DisableCompression")
	}
	if doer.base.ForceAttemptHTTP2 {
		t.Error("NewDualStackHTTPDoer 必须关闭 ForceAttemptHTTP2")
	}
	if doer.base.TLSNextProto == nil {
		t.Error("NewDualStackHTTPDoer 必须将 TLSNextProto 置为空 map 以禁用 HTTP/2")
	}

	reqLog := NewRequestLog(func() time.Time { return time.Date(2026, 12, 22, 12, 0, 0, 0, time.Local) })
	reqLog.SetEnabled(true)
	doer.SetRequestLog(reqLog)

	// Do 读取空 Content-Encoding 响应不应报 unexpected EOF。
	req, err := http.NewRequest(http.MethodGet, srv.URL+"/empty-ce", nil)
	if err != nil {
		t.Fatal(err)
	}
	resp, err := doer.Do(req)
	if err != nil {
		t.Fatalf("Do(/empty-ce): %v", err)
	}
	body, err := io.ReadAll(resp.Body)
	resp.Body.Close()
	if err != nil {
		t.Fatalf("ReadAll: %v", err)
	}
	if string(body) != `<html><input name="signupInputUserName"></html>` {
		t.Errorf("body = %q", string(body))
	}

	// DoNoRedirect 不跟随 302。
	req2, err := http.NewRequest(http.MethodGet, srv.URL+"/redirect", nil)
	if err != nil {
		t.Fatal(err)
	}
	resp2, err := doer.DoNoRedirect(req2)
	if err != nil {
		t.Fatalf("DoNoRedirect: %v", err)
	}
	resp2.Body.Close()
	if resp2.StatusCode != http.StatusFound || resp2.Header.Get("Location") != "/empty-ce" {
		t.Errorf("DoNoRedirect got status=%d location=%q", resp2.StatusCode, resp2.Header.Get("Location"))
	}

	if got := len(reqLog.Summaries(10)); got != 2 {
		t.Errorf("RequestLog 记录条数 = %d, want 2", got)
	}
}
