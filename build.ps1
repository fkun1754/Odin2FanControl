$ErrorActionPreference = "Stop"

$root = "E:\Program\Agent\Odin2FanControl"
$sdk = "$env:LOCALAPPDATA\Android\Sdk"
$bt = "$sdk\build-tools\35.0.0"
$platform = "$sdk\platforms\android-35\android.jar"

$aapt2 = "$bt\aapt2.exe"
$d8 = "$bt\d8.bat"
$zipalign = "$bt\zipalign.exe"
$apksigner = "$bt\apksigner.bat"

$build = "$root\build"
$gen = "$build\gen"
$obj = "$build\obj"
$dex = "$build\dex"
$resFlat = "$build\res.zip"
$ksDir = "$root\keystore"
$ks = "$ksDir\odin2fan.jks"

if (Test-Path $build) { Remove-Item -Recurse -Force $build }
New-Item -ItemType Directory -Force -Path $gen, $obj, $dex, $ksDir | Out-Null

# Generate local release/debug keystore once if missing
$keytool = "C:\Program Files\Java\jdk-17\bin\keytool.exe"
if (-not (Test-Path $ks)) {
    & $keytool -genkeypair -v -keystore $ks -storepass odin2fan -keypass odin2fan `
        -alias odin2fan -keyalg RSA -keysize 2048 -validity 10000 `
        -dname "CN=Odin2FanControl,O=Local,C=CN" | Out-Null
}

Write-Host "[1/5] Compiling resources..."
& $aapt2 compile --dir "$root\app\res" -o $resFlat
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }

Write-Host "[2/5] Linking APK..."
& $aapt2 link -I $platform `
    --manifest "$root\app\AndroidManifest.xml" `
    -A "$root\app\assets" `
    --java $gen `
    -o "$build\unsigned.apk" `
    $resFlat
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

Write-Host "[3/5] Compiling Java..."
$javaFiles = Get-ChildItem -Recurse -Filter "*.java" -Path "$root\app\src", $gen | ForEach-Object { $_.FullName }
& javac -source 11 -target 11 -encoding UTF-8 -classpath $platform -d $obj @javaFiles
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Host "[4/5] Building DEX..."
$classFiles = Get-ChildItem -Recurse -Filter "*.class" -Path $obj | ForEach-Object { $_.FullName }
& $d8 --min-api 31 --lib $platform --output $dex @classFiles
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Write-Host "[5/5] Packaging, aligning, signing..."
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open("$build\unsigned.apk", "Update")
[System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, "$dex\classes.dex", "classes.dex", [System.IO.Compression.CompressionLevel]::Optimal) | Out-Null
$zip.Dispose()

& $zipalign -f 4 "$build\unsigned.apk" "$build\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

$outApk = "$build\Odin2FanControl.apk"
& $apksigner sign --ks $ks --ks-key-alias odin2fan --ks-pass pass:odin2fan --key-pass pass:odin2fan --out $outApk "$build\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }

Write-Host "Built successfully: $outApk"
