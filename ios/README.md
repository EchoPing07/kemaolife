# iOS 构建说明

> 契约以 `../docs/contract.md` 为准，呈现层行为见 `../docs/ios.md`。本文件只说怎么把 IPA 造出来。

## 1. 前置工具

| 组件 | 版本 | 说明 |
|---|---|---|
| macOS + Xcode | 与本机已装版本一致 | `gomobile bind -target=ios` 必须在 macOS 上跑 |
| Go | 与 `../go.mod` 一致 | |
| `gomobile` / `gobind` | 与 `go.mod` 里的 `golang.org/x/mobile` 同版本 | |
| XcodeGen | 任意近期版本 | 由 `project.yml` 生成 `Kemaolife.xcodeproj`（生成物不入仓） |

```bash
go install golang.org/x/mobile/cmd/gomobile@"$(go list -m -f '{{.Version}}' golang.org/x/mobile)"
go install golang.org/x/mobile/cmd/gobind@"$(go list -m -f '{{.Version}}' golang.org/x/mobile)"
gomobile init
```

## 2. 生成 XCFramework

```bash
# 仓库根目录
./ios/scripts/bind.sh
```

产出 `ios/Frameworks/Kemaolife.xcframework`（构建产物，不入仓）。Swift 调用 `KemaolifeInit` / `KemaolifeCall`。

## 3. 生成工程并构建 IPA

```bash
./ios/scripts/build-ipa.sh
```

默认产出未签名 IPA：`dist/kemaolife-mobile_<版本>_ios.ipa`。安装与签名不在本期范围。

模拟器调试：

```bash
cd ios && xcodegen generate
xcodebuild -project Kemaolife.xcodeproj -scheme Kemaolife -destination 'platform=iOS Simulator,name=iPhone 27.2' -configuration Debug build
```

## 4. 时区

与 Android 相同：Swift 在 `Init` 时传入 `timeZone` 与 `timeZoneOffsetSeconds`，Go 门面已内嵌 `time/tzdata`。
