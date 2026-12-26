# Baixa o repositorio e instala os mods. Uso, no PowerShell:
# irm https://raw.githubusercontent.com/Shanu7002/mine-server----/main/usuarios/baixar.ps1 | iex
& {
    $ErrorActionPreference = "Stop"
    $ProgressPreference = "SilentlyContinue"
    [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
    $url = "https://github.com/Shanu7002/mine-server----/archive/refs/heads/main.zip"
    $dir = Join-Path ([IO.Path]::GetTempPath()) ("mine-server-" + [guid]::NewGuid().ToString("N"))
    try {
        New-Item -ItemType Directory -Path $dir | Out-Null
        Write-Host "Baixando os mods do servidor..."
        Invoke-WebRequest -Uri $url -OutFile (Join-Path $dir "repo.zip") -UseBasicParsing
        Expand-Archive -LiteralPath (Join-Path $dir "repo.zip") -DestinationPath $dir
        $script = @(Get-ChildItem -LiteralPath $dir -Recurse -Filter "instalar.ps1")[0].FullName
        & (Get-Process -Id $PID).Path -NoProfile -ExecutionPolicy Bypass -File $script
    }
    catch { Write-Host "Nao deu certo: $($_.Exception.Message)" -ForegroundColor Red }
    finally { if (Test-Path -LiteralPath $dir) { Remove-Item -LiteralPath $dir -Recurse -Force } }
}
