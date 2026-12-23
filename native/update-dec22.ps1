# Widget quick add, morning review and the To do widget. Run inside the Hestia-app folder:  irm https://raw.githubusercontent.com/kaindlm/hestia/main/native/update-dec22.ps1 | iex
$ErrorActionPreference = 'Stop'
$utf8 = New-Object System.Text.UTF8Encoding($false)
if (-not (Test-Path 'capacitor.config.json') -or -not (Select-String -Path 'capacitor.config.json' -Pattern 'com.matt.hestia' -Quiet)) { throw 'Run this inside the Hestia-app folder.' }
$raw = 'https://raw.githubusercontent.com/kaindlm/hestia/main'
$java = 'android\app\src\main\java\com\matt\hestia'
Invoke-WebRequest -Uri "$raw/www/index.html" -OutFile 'www\index.html'
foreach ($f in 'HestiaNativePlugin','HestiaWidget','QuickAddActivity','MorningReviewReceiver','WidgetTapActivity','TodoWidget','TodoListActivity') { Invoke-WebRequest -Uri "$raw/native/java/$f.java" -OutFile "$java\$f.java" }
$res = 'android\app\src\main\res'
New-Item -ItemType Directory -Force -Path "$res\layout","$res\xml" | Out-Null
foreach ($f in 'todo_widget','todo_widget_row') { Invoke-WebRequest -Uri "$raw/native/layout/$f.xml" -OutFile "$res\layout\$f.xml" }
Invoke-WebRequest -Uri "$raw/native/xml/todo_widget_info.xml" -OutFile "$res\xml\todo_widget_info.xml"
$m = (Resolve-Path 'android\app\src\main\AndroidManifest.xml').Path
$t = [IO.File]::ReadAllText($m)
$perms = 'USE_FULL_SCREEN_INTENT','USE_EXACT_ALARM','RECEIVE_BOOT_COMPLETED','POST_NOTIFICATIONS'
$add = ''
foreach ($p in $perms) { if (-not $t.Contains("android.permission.$p")) { $add += '<uses-permission android:name="android.permission.' + $p + '" />' + "`n    " } }
if ($add) { $i = $t.IndexOf('<application'); if ($i -lt 0) { throw "Couldn't find <application in the manifest. Send Claude this message." }; $t = $t.Substring(0, $i) + $add + $t.Substring($i); Write-Host '  added: permissions' } else { Write-Host '  already done: permissions' }
$inApp = ''
if (-not $t.Contains('.WidgetTapActivity')) { $inApp += '<activity android:name=".WidgetTapActivity" android:exported="false" android:theme="@android:style/Theme.Translucent.NoTitleBar" android:excludeFromRecents="true" android:noHistory="true" android:taskAffinity="" />' + "`n        " }
if (-not $t.Contains('.QuickAddActivity')) { $inApp += '<activity android:name=".QuickAddActivity" android:exported="false" android:theme="@android:style/Theme.DeviceDefault.Dialog" android:excludeFromRecents="true" android:noHistory="true" android:taskAffinity="" android:windowSoftInputMode="stateAlwaysVisible" />' + "`n        " }
if (-not $t.Contains('.MorningReviewReceiver')) { $inApp += '<receiver android:name=".MorningReviewReceiver" android:exported="false"><intent-filter><action android:name="android.intent.action.BOOT_COMPLETED" /><action android:name="android.intent.action.MY_PACKAGE_REPLACED" /></intent-filter></receiver>' + "`n        " }
if (-not $t.Contains('.TodoListActivity')) { $inApp += '<activity android:name=".TodoListActivity" android:exported="false" android:theme="@android:style/Theme.Translucent.NoTitleBar" android:excludeFromRecents="true" android:noHistory="true" android:taskAffinity="" />' + "`n        " }
if (-not $t.Contains('.TodoWidget"')) { $inApp += '<receiver android:name=".TodoWidget" android:exported="true" android:label="To do"><intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE" /></intent-filter><meta-data android:name="android.appwidget.provider" android:resource="@xml/todo_widget_info" /></receiver>' + "`n        " }
if ($inApp) { $j = $t.LastIndexOf('</application>'); if ($j -lt 0) { throw "Couldn't find </application> in the manifest. Send Claude this message." }; $t = $t.Substring(0, $j) + $inApp + $t.Substring($j); Write-Host '  added: activities/receiver' } else { Write-Host '  already done: activities/receiver' }
[IO.File]::WriteAllText($m, $t, $utf8)
Write-Host 'Done. Next: npx cap sync'
