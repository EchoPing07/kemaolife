package model

import (
	"encoding/json"
	"strings"
	"testing"
)

func TestNormalizedElectricityProvider(t *testing.T) {
	cases := []struct {
		raw  string
		want string
	}{
		{"", ElectricityProviderWanxiao},
		{"   ", ElectricityProviderWanxiao},
		{"wanxiao", ElectricityProviderWanxiao},
		{"WANXIAO", ElectricityProviderWanxiao},
		{"unknown", ElectricityProviderWanxiao},
		{"qydkcz", ElectricityProviderQydkcz},
		{"  Qydkcz \t", ElectricityProviderQydkcz},
	}
	for _, tc := range cases {
		cfg := Config{ElectricityProvider: tc.raw}
		if got := cfg.NormalizedElectricityProvider(); got != tc.want {
			t.Errorf("NormalizedElectricityProvider(%q) = %q, want %q", tc.raw, got, tc.want)
		}
	}
}

func TestElectricityAuthAndCredentials(t *testing.T) {
	t.Run("inherit edu credentials by default", func(t *testing.T) {
		cfg := Config{
			StudentID:   " <学号> ",
			EduPassword: "<教务密码>",
		}
		if cfg.ElectricityUsesSeparateAuth() {
			t.Fatal("默认不应开启独立电费认证")
		}
		id, pass := cfg.ElectricityCredentials()
		if id != "<学号>" || pass != "<教务密码>" {
			t.Fatalf("got (%q, %q), want (<学号>, <教务密码>)", id, pass)
		}
		if cfg.ElectricityStudent() != id {
			t.Errorf("ElectricityStudent = %q, want %q", cfg.ElectricityStudent(), id)
		}
	})

	t.Run("separate auth uses dedicated credentials only", func(t *testing.T) {
		cfg := Config{
			StudentID:               "<教务学号>",
			EduPassword:             "<教务密码>",
			ElectricitySeparateAuth: true,
			ElectricityStudentID:    " <电费学号> ",
			ElectricityPassword:     "<电费密码>",
		}
		if !cfg.ElectricityUsesSeparateAuth() {
			t.Fatal("应为独立认证")
		}
		id, pass := cfg.ElectricityCredentials()
		if id != "<电费学号>" || pass != "<电费密码>" {
			t.Fatalf("got (%q, %q), want (<电费学号>, <电费密码>)", id, pass)
		}
		if cfg.ElectricityStudent() != id {
			t.Errorf("ElectricityStudent = %q, want %q", cfg.ElectricityStudent(), id)
		}
	})

	t.Run("separate auth never falls back to edu password or student id", func(t *testing.T) {
		cfg := Config{
			StudentID:               "<教务学号>",
			EduPassword:             "<教务密码>",
			ElectricitySeparateAuth: true,
			ElectricityStudentID:    "<电费学号>",
			ElectricityPassword:     "",
		}
		id, pass := cfg.ElectricityCredentials()
		if id != "<电费学号>" || pass != "" {
			t.Fatalf("独立认证缺少密码时绝不能混用教务密码: got (%q, %q)", id, pass)
		}

		cfgNoID := Config{
			StudentID:               "<教务学号>",
			EduPassword:             "<教务密码>",
			ElectricitySeparateAuth: true,
		}
		id2, pass2 := cfgNoID.ElectricityCredentials()
		if id2 != "" || pass2 != "" || cfgNoID.ElectricityStudent() != "" {
			t.Fatalf("显式独立认证缺少学号时不应回落教务凭据: got (%q, %q, %q)", id2, pass2, cfgNoID.ElectricityStudent())
		}
	})

	t.Run("legacy config with ElectricityStudentID treats as separate auth without mixing edu password", func(t *testing.T) {
		cfg := Config{
			StudentID:            "<教务学号>",
			EduPassword:          "<教务密码>",
			ElectricityStudentID: " <独立学号> ",
		}
		if !cfg.ElectricityUsesSeparateAuth() {
			t.Fatal("老配置填了 ElectricityStudentID 应兼容为独立认证")
		}
		id, pass := cfg.ElectricityCredentials()
		if id != "<独立学号>" || pass != "" {
			t.Fatalf("老配置独立学号绝不能混用教务密码: got (%q, %q)", id, pass)
		}
		if cfg.ElectricityStudent() != "<独立学号>" {
			t.Errorf("ElectricityStudent = %q", cfg.ElectricityStudent())
		}
	})
}

func TestElectricityReportJSONMarshaling(t *testing.T) {
	rep := ElectricityReport{
		Status: ElectricityStatus{
			Provider:     ElectricityProviderQydkcz,
			RoomName:     "<楼栋>-<房间>",
			Balance:      42.5,
			Unit:         "度",
			BusinessType: 0,
			CollectedAt:  "2026-12-22T12:00:00+08:00",
		},
		Usage: nil,
	}
	raw, err := json.Marshal(rep)
	if err != nil {
		t.Fatalf("Marshal: %v", err)
	}
	s := string(raw)
	if !strings.Contains(s, `"provider":"qydkcz"`) {
		t.Errorf("JSON 缺少 provider: %s", s)
	}
	if !strings.Contains(s, `"usage":null`) {
		t.Errorf("qydkcz 的 usage 必须序列化为 null: %s", s)
	}
	if strings.Contains(s, "leiji") || strings.Contains(s, "totalUse") {
		t.Errorf("禁止新增 leiji / totalUse 字段: %s", s)
	}
}
