#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
APP="$ROOT/android/app"
PKG_DIR="$APP/src/main/java/com/canfigvpn/clashoffline"
mkdir -p "$PKG_DIR"
cp "$ROOT/android-native/LocalMultiplayerPlugin.java" "$PKG_DIR/LocalMultiplayerPlugin.java"
MAIN="$PKG_DIR/MainActivity.java"
if [ ! -f "$MAIN" ]; then
cat > "$MAIN" <<'JAVA'
package com.canfigvpn.clashoffline;
import android.os.Bundle;
import com.getcapacitor.BridgeActivity;
public class MainActivity extends BridgeActivity {
  @Override public void onCreate(Bundle savedInstanceState) {
    registerPlugin(LocalMultiplayerPlugin.class);
    super.onCreate(savedInstanceState);
  }
}
JAVA
else
  if ! grep -q 'LocalMultiplayerPlugin.class' "$MAIN"; then
    python3 - "$MAIN" <<'PY'
import pathlib,sys
p=pathlib.Path(sys.argv[1]); s=p.read_text()
s=s.replace('import com.getcapacitor.BridgeActivity;', 'import com.getcapacitor.BridgeActivity;\nimport com.canfigvpn.clashoffline.LocalMultiplayerPlugin;')
needle='super.onCreate(savedInstanceState);'
if needle not in s: raise SystemExit('MainActivity onCreate anchor not found')
s=s.replace(needle,'registerPlugin(LocalMultiplayerPlugin.class);\n    '+needle,1)
p.write_text(s)
PY
  fi
fi
MANIFEST="$APP/src/main/AndroidManifest.xml"
python3 - "$MANIFEST" <<'PY'
import pathlib,sys
p=pathlib.Path(sys.argv[1]); s=p.read_text()
perms=[
'android.permission.ACCESS_WIFI_STATE',
'android.permission.CHANGE_WIFI_STATE',
'android.permission.ACCESS_FINE_LOCATION',
'android.permission.NEARBY_WIFI_DEVICES'
]
for perm in perms:
    tag=f'<uses-permission android:name="{perm}" />'
    if perm not in s: s=s.replace('<application',tag+'\n    <application',1)
feature='<uses-feature android:name="android.hardware.wifi.direct" android:required="false" />'
if 'android.hardware.wifi.direct' not in s: s=s.replace('<application',feature+'\n    <application',1)
p.write_text(s)
PY
