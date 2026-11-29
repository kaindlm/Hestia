# Adds the Hestia link to Atlas. Run inside the Atlas-app folder:  irm https://raw.githubusercontent.com/kaindlm/hestia/main/atlas-link/patch-atlas.ps1 | iex
$ErrorActionPreference = 'Stop'
$raw = 'https://raw.githubusercontent.com/kaindlm/hestia/main/atlas-link'
$utf8 = New-Object System.Text.UTF8Encoding($false)
function Edit-Text($path, $find, $replace, $marker) {
  $full = (Resolve-Path $path).Path
  $t = [IO.File]::ReadAllText($full)
  if ($t.Contains($marker)) { Write-Host "  already done: $path"; return }
  if (-not $t.Contains($find)) { throw "Couldn't find the spot in $path. Send Claude this message." }
  $i = $t.IndexOf($find)
  $t = $t.Substring(0, $i) + $replace + $t.Substring($i + $find.Length)
  [IO.File]::WriteAllText($full, $t, $utf8)
  Write-Host "  changed: $path"
}
if (-not (Test-Path 'capacitor.config.json') -or -not (Select-String -Path 'capacitor.config.json' -Pattern 'com.yourname.atlas' -Quiet)) { throw 'Run this inside the Atlas-app folder.' }
$java = 'android\app\src\main\java\com\yourname\atlas'
if (-not (Test-Path "$java\MainActivity.java")) { throw "Couldn't find $java\MainActivity.java. Send Claude this message." }

Write-Host 'Atlas app file'
$block = @'
/* ============ HESTIA LINK: a short summary Hestia reads on the same phone (weight pace, last weigh-in, workout days) ============ */
function hestiaLink(){const L=window.Capacitor&&window.Capacitor.Plugins&&window.Capacitor.Plugins.AtlasLink;if(!L||Store.mode==="loading")return;
  try{const g=goal(),T=weightTrend(),W=GOAL_WORDS[g.dir],o={v:1,made:today(),last:T.last||null,zone:null,words:null,cal:0};
    if(T.ok){const S=goalStatus(g,T.rate);o.zone=S.zone;o.words=W[S.zone];if(S.zone==="low"||S.zone==="high")o.cal=S.cal}
    const from=addD(today(),-400);o.workouts=allSessions().filter(x=>x.date&&x.date>=from).map(x=>({d:x.date,n:String(x.dayName||"Workout").slice(0,40)})).slice(-400);
    L.save({json:JSON.stringify(o)}).catch(()=>{})}catch(e){console.warn("hestia link",e)}}
(function(){const A=window.Capacitor&&window.Capacitor.Plugins&&window.Capacitor.Plugins.App;if(A&&A.addListener)A.addListener("resume",()=>later("hlink",hestiaLink,1500))})();
'@
Edit-Text 'www\index.html' 'this.q[n]=p; return p;' 'this.q[n]=p; if(typeof hestiaLink==="function")later("hlink",hestiaLink,1500); return p;' 'later("hlink",hestiaLink,1500); return p;'
Edit-Text 'www\index.html' 'Store.init().then(async()=>{migrateSS();' ($block + 'Store.init().then(async()=>{migrateSS();') 'HESTIA LINK'
Edit-Text 'www\index.html' 'render();reschedule();hcSync(false)' 'render();reschedule();hestiaLink();hcSync(false)' 'reschedule();hestiaLink();'

Write-Host 'Native files'
Invoke-WebRequest -Uri "$raw/AtlasLinkPlugin.java" -OutFile "$java\AtlasLinkPlugin.java"
Invoke-WebRequest -Uri "$raw/AtlasSummaryProvider.java" -OutFile "$java\AtlasSummaryProvider.java"
$ma = (Resolve-Path "$java\MainActivity.java").Path
$t = [IO.File]::ReadAllText($ma)
if ($t.Contains('AtlasLinkPlugin')) { Write-Host '  already done: MainActivity.java' }
elseif ($t -match 'extends\s+BridgeActivity\s*\{') { $t = [regex]::Replace($t, 'extends\s+BridgeActivity\s*\{', '$0 { registerPlugin(AtlasLinkPlugin.class); }', 1); [IO.File]::WriteAllText($ma, $t, $utf8); Write-Host '  changed: MainActivity.java' }
else { throw "MainActivity.java looks different than expected. Send Claude this message." }

Write-Host 'Manifest'
$m = 'android\app\src\main\AndroidManifest.xml'
Edit-Text $m '<application' ('<permission android:name="com.matt.link.READ_ATLAS" android:protectionLevel="signature" />' + "`n    " + '<application') 'com.matt.link.READ_ATLAS" android:protectionLevel'
Edit-Text $m '</application>' ('    <provider android:name=".AtlasSummaryProvider" android:authorities="com.yourname.atlas.hestialink" android:exported="true" android:readPermission="com.matt.link.READ_ATLAS" />' + "`n    " + '</application>') 'AtlasSummaryProvider'
Write-Host 'Done. Next: npx cap sync'
