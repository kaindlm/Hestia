# Lets Hestia read Atlas. Run inside the Hestia-app folder:  irm https://raw.githubusercontent.com/kaindlm/hestia/main/atlas-link/patch-hestia.ps1 | iex
$ErrorActionPreference = 'Stop'
$utf8 = New-Object System.Text.UTF8Encoding($false)
if (-not (Test-Path 'capacitor.config.json') -or -not (Select-String -Path 'capacitor.config.json' -Pattern 'com.matt.hestia' -Quiet)) { throw 'Run this inside the Hestia-app folder.' }
Invoke-WebRequest -Uri 'https://raw.githubusercontent.com/kaindlm/hestia/main/www/index.html' -OutFile 'www\index.html'
Invoke-WebRequest -Uri 'https://raw.githubusercontent.com/kaindlm/hestia/main/native/java/HestiaNativePlugin.java' -OutFile 'android\app\src\main\java\com\matt\hestia\HestiaNativePlugin.java'
$m = (Resolve-Path 'android\app\src\main\AndroidManifest.xml').Path
$t = [IO.File]::ReadAllText($m)
if ($t.Contains('com.matt.link.READ_ATLAS')) { Write-Host '  already done: manifest' }
else {
  $i = $t.IndexOf('<application'); if ($i -lt 0) { throw "Couldn't find <application in the manifest. Send Claude this message." }
  $add = '<uses-permission android:name="com.matt.link.READ_ATLAS" />' + "`n    " + '<queries><package android:name="com.yourname.atlas" /></queries>' + "`n    "
  [IO.File]::WriteAllText($m, $t.Substring(0, $i) + $add + $t.Substring($i), $utf8); Write-Host '  changed: manifest'
}
Write-Host 'Done. Next: npx cap sync'
