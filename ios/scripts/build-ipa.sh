#!/bin/sh
set -eu
ROOT="$(CDPATH= cd -- "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"
VERSION="$(sed -n 's/.*Version = "\(.*\)"/\1/p' internal/version/version.go | head -n 1)"
if [ ! -d ios/Frameworks/Kemaolife.xcframework ]; then
  ./ios/scripts/bind.sh
fi
python3 ios/scripts/generate-appicon.py
cd ios
xcodegen generate
DERIVED="$ROOT/ios/DerivedData"
rm -rf "$DERIVED"
xcodebuild \
  -project Kemaolife.xcodeproj \
  -scheme Kemaolife \
  -configuration Release \
  -destination 'generic/platform=iOS' \
  -derivedDataPath "$DERIVED" \
  CODE_SIGNING_ALLOWED=NO \
  CODE_SIGNING_REQUIRED=NO \
  CODE_SIGN_IDENTITY="" \
  DEVELOPMENT_TEAM="" \
  build
APP="$DERIVED/Build/Products/Release-iphoneos/Kemaolife.app"
if [ ! -d "$APP" ]; then
  echo "missing $APP" >&2
  exit 1
fi
STAGE="$ROOT/dist/ipa-stage"
rm -rf "$STAGE"
mkdir -p "$STAGE/Payload" "$ROOT/dist"
cp -R "$APP" "$STAGE/Payload/Kemaolife.app"
IPA="$ROOT/dist/kemaolife-mobile_${VERSION}_ios.ipa"
rm -f "$IPA"
(cd "$STAGE" && zip -qry "$IPA" Payload)
echo "$IPA"
