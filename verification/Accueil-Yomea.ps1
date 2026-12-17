# Test sur Yomea debug en français, portrait, avec plusieurs lectures locales visibles.
# Évite de sélectionner une œuvre ou de changer la progression.
param([string]$Adb='D:/YomeaBuild/sdk/platform-tools/adb.exe', [string]$OutputDirectory='D:/YomeaBuild/Yomea-015')
$pkg='com.dofsan.yomea.debug'
$ErrorActionPreference='Stop'
$dir=Join-Path $OutputDirectory (Get-Date -Format 'yyyyMMdd-HHmmss')
New-Item -ItemType Directory -Path $dir -Force|Out-Null
Add-Type -AssemblyName System.Drawing
function Assert-YomeaFocus {
 $focus=& $adb shell dumpsys activity activities|Select-String 'topResumedActivity='
 if(($focus.Line -join "") -notmatch 'com\.dofsan\.yomea\.debug/org\.koitharu\.kotatsu\.'){throw 'Yomea not foreground'}
}
function Read-YomeaTree {
 Assert-YomeaFocus
 for($i=0;$i -lt 3;$i++){
 $xml=(& $adb exec-out uiautomator dump /dev/tty) -join ''
 if($xml -match '</hierarchy>' -and $xml.Contains($pkg)){break}
 Start-Sleep -Milliseconds 650
 }
 if(!$xml.Contains($pkg)){throw 'Yomea UI unavailable'}
 $tree=[xml]([regex]::Match($xml,'<hierarchy.*?</hierarchy>').Value)
 foreach($n in $tree.SelectNodes("//node[@package='$pkg']")){
 if($n.bounds -match '^\[(\d+),(\d+)\]\[(\d+),(\d+)\]$'){
 $x=([int]$Matches[1]+[int]$Matches[3])/2;$y=([int]$Matches[2]+[int]$Matches[4])/2
 $label=$n.'content-desc';if(!$label){$label=$n.text};if((!$label -or $label -match '^[0-9]+$') -and $y -gt 2180){$label=$n.SelectSingleNode("./node[@content-desc!='']").'content-desc';if(!$label){$label=$n.SelectSingleNode("./node[@text!='']").text}}
 [pscustomobject]@{Name=$label;Id=($n.'resource-id' -split '/')[-1];Active=$n.selected;Click=$n.clickable;X=[int]$x;Y=[int]$y;W=([int]$Matches[3]-[int]$Matches[1]);H=([int]$Matches[4]-[int]$Matches[2])}
 }}
}
function Save-YomeaScreen([string]$name) {
 Assert-YomeaFocus
 $proc=New-Object System.Diagnostics.Process;$proc.StartInfo.FileName=$adb;$proc.StartInfo.Arguments='exec-out screencap -p';$proc.StartInfo.UseShellExecute=$false;$proc.StartInfo.RedirectStandardOutput=$true;$proc.StartInfo.CreateNoWindow=$true;[void]$proc.Start()
 $file=[System.IO.File]::Create("$dir/$name.png");try{$proc.StandardOutput.BaseStream.CopyTo($file)}finally{$file.Dispose()};$proc.WaitForExit()
 $src=[System.Drawing.Image]::FromFile("$dir/$name.png");$thumb=$src.GetThumbnailImage(360,[int](360*$src.Height/$src.Width),$null,[IntPtr]::Zero);$thumb.Save("$dir/$name-small.png",[System.Drawing.Imaging.ImageFormat]::Png);$thumb.Dispose();$src.Dispose()
 "Capture $name"
}
function Invoke-YomeaTap([string]$label,[int]$minY=0){
 $target=@(Read-YomeaTree | Where-Object {$_.W -gt 0 -and $_.H -gt 0 -and ($_.Name -eq $label -or $_.Id -eq $label) -and $_.Y -ge $minY -and $_.Click -eq 'true'})
 if($target.Count -ne 1){throw "Yomea target $label count $($target.Count)"}
 Assert-YomeaFocus
 & $adb shell input tap $target[0].X $target[0].Y
 Start-Sleep -Milliseconds 1900
}
function Invoke-YomeaBack {Assert-YomeaFocus; & $adb shell input keyevent BACK; Start-Sleep -Milliseconds 900}
$processId=& $adb shell pidof $pkg
$width=[int]((& $adb shell wm size|Select-Object -Last 1) -replace '^.*: (\d+)x.*$','$1')
$density=[int]((& $adb shell wm density |Select-Object -Last 1) -replace '^.*: ','') / 160.0
$names=@('Accueil','Explorer','Index','Nouveautés','Collection')
function Test-YomeaDock([string]$selected){
 $tree=@(Read-YomeaTree)
 if($tree.Name -match 'Am[eé]thyst|Importer Redo'){throw 'Ancien libellé'}
 $tabs=@($tree | Where-Object {$_.Name -in $names -and ($_.Click -eq 'true' -or $_.Active -eq 'true') -and $_.Y -gt $width} | Sort-Object X)
 "Onglet $selected, centre $($tabs[2].X), zone $($tabs[2].W) x $($tabs[2].H)"
 if($tabs.Count -ne 5 -or ($tabs.Name -join ',') -ne ($names -join ',')){throw 'Ordre des cinq commandes'}
 if([math]::Abs($tabs[2].X-$width/2) -gt 1){throw 'Centrage'}
 foreach($tab in $tabs){
 if($tab.H -lt ($density*48-1) -or $tab.W -lt ($density*48-1)){throw 'Taille'}
 if($tab.Name -eq $selected -and $tab.Active -ne 'true'){throw "Sélection $selected"}
 }
 if((& $adb shell pidof $pkg) -ne $processId){throw 'Redémarrage'}
}

function Test-YomeaHome {
 Test-YomeaDock 'Accueil'
 $nodes=@(Read-YomeaTree)
 if('home_scroll' -notin $nodes.Id -or 'search_bar' -in $nodes.Id){throw 'Structure accueil'}
 $hero=($nodes|Where-Object Id -eq yomea_current_book).Name
 $shelf=@($nodes|Where-Object Id -eq home_book_title)
 if($hero -and $hero -in $shelf.Name){throw 'Doublon de reprise'}
 "Titres visibles dans le rayon $($shelf.Count)"
}
function Measure-YomeaIdle {
 Assert-YomeaFocus
 $before=(& $adb shell dumpsys gfxinfo $pkg |Select-String 'Total frames rendered:').Line
 $clock=[Diagnostics.Stopwatch]::StartNew()
 Start-Sleep -Milliseconds 2000
 $after=(& $adb shell dumpsys gfxinfo $pkg |Select-String 'Total frames rendered:').Line
 $clock.Stop()
 if(!$before -or !$after){throw 'Aucune mesure'}
 $delta=[int]($after -replace '\D','')-[int]($before -replace '\D','')
 "Images au repos $delta en $($clock.ElapsedMilliseconds) ms"
}
$screenHeight=[int]((& $adb shell wm size |Select-Object -Last 1) -replace '^.*x','')
if($screenHeight -le $width){throw 'Portrait requis'}
Test-YomeaHome
Save-YomeaScreen accueil
Measure-YomeaIdle
Invoke-YomeaTap home_all
if((& $adb shell dumpsys activity activities|Select-String 'topResumedActivity=') -notmatch 'HistoryActivity'){throw 'Journal non ouvert'}
'Journal ouvert'
Invoke-YomeaBack
Test-YomeaDock 'Accueil'
Invoke-YomeaTap Explorer $width
Test-YomeaDock 'Explorer'
Save-YomeaScreen explorer
Invoke-YomeaBack
Test-YomeaDock 'Accueil'
Assert-YomeaFocus
& $adb shell input swipe ([int]($width*0.48)) ([int]($screenHeight*0.626)) ([int]($width*0.48)) ([int]($screenHeight*0.061)) 480
Start-Sleep -Seconds 2
Save-YomeaScreen fil
Measure-YomeaIdle
Measure-YomeaIdle
$nodes=@(Read-YomeaTree)
if('home_releases' -notin $nodes.Id){throw 'Fil absent'}
Invoke-YomeaTap home_releases
Test-YomeaDock 'Nouveautés'
Invoke-YomeaBack
Test-YomeaDock 'Accueil'
& $adb shell dumpsys gfxinfo $pkg|Select-String 'Janky frames:|Total frames rendered:|percentile:|Number of ANRs:'
