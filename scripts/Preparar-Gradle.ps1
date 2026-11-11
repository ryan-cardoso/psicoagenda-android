$ErrorActionPreference = "Stop"
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$target = Join-Path $projectRoot "gradle\wrapper\gradle-wrapper.jar"
$expected = "81a82aaea5abcc8ff68b3dfcb58b3c3c429378efd98e7433460610fecd7ae45f"
$url = "https://services.gradle.org/distributions/gradle-8.13-wrapper.jar"
Write-Host ""
Write-Host "PsicoAgenda - preparacao do Gradle oficial" -ForegroundColor Cyan
Write-Host "O arquivo sera obtido de services.gradle.org e verificado por SHA-256."
try {
    if (-not (Test-Path $target)) {
        $temp = "$target.download"
        if (Test-Path $temp) { Remove-Item $temp -Force }
        Invoke-WebRequest -Uri $url -OutFile $temp -UseBasicParsing
        $actual = (Get-FileHash -Algorithm SHA256 $temp).Hash.ToLowerInvariant()
        if ($actual -ne $expected) {
            Remove-Item $temp -Force
            throw "O arquivo nao corresponde a versao oficial verificada. Nenhum arquivo sera executado."
        }
        Move-Item -Path $temp -Destination $target -Force
    } else {
        $actual = (Get-FileHash -Algorithm SHA256 $target).Hash.ToLowerInvariant()
        if ($actual -ne $expected) { throw "Wrapper existente com checksum incorreto. Apague gradle-wrapper.jar e tente novamente." }
    }
    Write-Host "Gradle Wrapper: checksum correto!" -ForegroundColor Green
    Write-Host "Agora abra a pasta PsicoAgenda_Android_Etapa1 no Android Studio."
} catch {
    Write-Host "ERRO: $($_.Exception.Message)" -ForegroundColor Red
    Write-Host "Verifique sua internet e tente novamente."
    exit 1
}
