# Instala ou tira o medidor de temperatura. Quem chama e o instalar.ps1, e o Windows pede permissão de administrador.
# Usa dois programas livres e assinados: LibreHardwareMonitor (lê os sensores) e PawnIO (o driver que ele precisa).
param(
    [string]$Zip = "",
    [string]$Driver = "",
    [string]$Usuario = "",
    [string]$Resultado = "",
    [switch]$Tirar
)

$ErrorActionPreference = "Stop"
$SHA_ZIP = "086D9F1B5A99E643EDC2CFAAAC16051685B551E4C5AC0B32A57C58C0E529C001"
$SHA_DRIVER = "A3A46226C5E2824F4CDD42BE0EECBABFC672C86F7889710F5AB1E6AD385B47A0"
$TAREFA = "Temperatura do Minecraft"
$REGRA = "Temperatura do Minecraft (so neste PC)"
$casa = Join-Path $env:ProgramFiles "Temperatura do Minecraft"

function Parar {
    Get-Process -Name "LibreHardwareMonitor" -ErrorAction SilentlyContinue | Where-Object { $_.Path -and $_.Path.StartsWith($casa) } | Stop-Process -Force
    Start-Sleep -Milliseconds 700
}

try {
    Unregister-ScheduledTask -TaskName $TAREFA -Confirm:$false -ErrorAction SilentlyContinue
    Parar
    if (Test-Path -LiteralPath $casa) { Remove-Item -LiteralPath $casa -Recurse -Force }
    Get-NetFirewallRule -DisplayName $REGRA -ErrorAction SilentlyContinue | Remove-NetFirewallRule

    if (-not $Tirar) {
        # Só administrador escreve nesta pasta. Confere depois de copiar, para ninguém trocar o arquivo no caminho.
        New-Item -ItemType Directory -Path $casa -Force | Out-Null
        $zipSeguro = Join-Path $casa "baixado.zip"
        $driverSeguro = Join-Path $casa "PawnIO_setup.exe"
        Copy-Item -LiteralPath $Zip -Destination $zipSeguro
        Copy-Item -LiteralPath $Driver -Destination $driverSeguro
        if ((Get-FileHash -LiteralPath $zipSeguro -Algorithm SHA256).Hash -ne $SHA_ZIP) { throw "O LibreHardwareMonitor baixado não confere." }
        if ((Get-FileHash -LiteralPath $driverSeguro -Algorithm SHA256).Hash -ne $SHA_DRIVER) { throw "O PawnIO baixado não confere." }
        Expand-Archive -LiteralPath $zipSeguro -DestinationPath $casa -Force
        Remove-Item -LiteralPath $zipSeguro

        # Se já tem um PawnIO de outro programa, deixa o que está lá.
        if (-not (Test-Path "HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall\PawnIO")) {
            $p = Start-Process -FilePath $driverSeguro -ArgumentList "-install", "-silent" -Wait -PassThru
            if (@(0, 1641, 3010) -notcontains $p.ExitCode) { throw "O driver PawnIO não instalou (código $($p.ExitCode))." }
        }

        # Escondido ao lado do relógio, só com processador e placa de vídeo, e com os números na porta 8085.
        $opcoes = [ordered]@{ startMinMenuItem = "true"; minTrayMenuItem = "true"; minCloseMenuItem = "true"; runWebServerMenuItem = "true"; listenerPort = "8085"
            mainboardMenuItem = "false"; ramMenuItem = "false"; powerMonitorMenuItem = "false"; fanControllerMenuItem = "false"; hddMenuItem = "false"
            nicMenuItem = "false"; psuMenuItem = "false"; batteryMenuItem = "false" }
        $linhas = $opcoes.GetEnumerator() | ForEach-Object { "    <add key=`"$($_.Key)`" value=`"$($_.Value)`" />" }
        $xml = "<?xml version=`"1.0`" encoding=`"utf-8`"?>`n<configuration>`n  <appSettings>`n" + ($linhas -join "`n") + "`n  </appSettings>`n</configuration>`n"
        [IO.File]::WriteAllText((Join-Path $casa "LibreHardwareMonitor.config"), $xml)

        # Ninguém da rede lê: só este PC.
        New-NetFirewallRule -DisplayName $REGRA -Direction Inbound -Action Block -Protocol TCP -LocalPort 8085 | Out-Null

        # O jogo liga e desliga por esta tarefa, sem pedir permissão toda vez. Ela não liga junto com o Windows.
        $acao = New-ScheduledTaskAction -Execute (Join-Path $casa "LibreHardwareMonitor.exe") -WorkingDirectory $casa
        $quem = New-ScheduledTaskPrincipal -UserId $Usuario -LogonType Interactive -RunLevel Highest
        $ajuste = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries -ExecutionTimeLimit ([TimeSpan]::Zero) -MultipleInstances IgnoreNew
        Register-ScheduledTask -TaskName $TAREFA -Action $acao -Principal $quem -Settings $ajuste | Out-Null
    }
    if ($Resultado) { [IO.File]::WriteAllText($Resultado, "ok") }
}
catch {
    if ($Resultado) { [IO.File]::WriteAllText($Resultado, $_.Exception.Message) }
    exit 1
}
