# Instala os mods do servidor na pasta do Minecraft.
# Uso: instalar.bat            (pasta padrão)
#      instalar.bat -Pasta "D:\Jogos\.minecraft"
param(
    [string]$Pasta = "",
    [string]$Api = "https://api.modrinth.com/v2",
    [string]$FabricMeta = "https://meta.fabricmc.net/v2"
)

$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"
[Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
$temp = $null

function Perguntar([string]$pergunta) {
    try { return "$(Read-Host $pergunta)".Trim() }
    catch {
        Write-Host "Não deu para perguntar aqui: $($_.Exception.Message) Fica valendo a resposta do Enter." -ForegroundColor Yellow
        return ""
    }
}

# Roda o temperatura.ps1 como administrador e devolve "ok" ou o erro.
function Administrar([string]$opcoes) {
    $recado = Join-Path $temp "temperatura.txt"
    $script = Join-Path (Join-Path $PSScriptRoot "telemetria") "temperatura.ps1"
    Start-Process -FilePath "powershell.exe" -Verb RunAs -Wait -WindowStyle Hidden -ArgumentList "-NoProfile -ExecutionPolicy Bypass -File `"$script`" $opcoes -Resultado `"$recado`""
    if (Test-Path -LiteralPath $recado) { return [IO.File]::ReadAllText($recado) }
    return "o Windows não deu permissão."
}

# Com o jogo aberto, o Windows não deixa mover os mods. Mover para o mesmo lugar testa isso sem mudar nada.
function ModsEmUso {
    foreach ($jar in @(Get-ChildItem -LiteralPath $destino -Filter "*.jar" -File -ErrorAction SilentlyContinue)) {
        try { [IO.File]::Move($jar.FullName, $jar.FullName) }
        catch [IO.IOException] { return $true }
    }
    return $false
}

try {
    $lista = Get-Content -LiteralPath (Join-Path $PSScriptRoot "mods.json") -Raw -Encoding UTF8 | ConvertFrom-Json

    if (-not $Pasta) { $Pasta = Join-Path $env:APPDATA ".minecraft" }
    if (-not (Test-Path -LiteralPath $Pasta -PathType Container)) {
        throw "Não achei a pasta do Minecraft em: $Pasta`nAbra o jogo uma vez pelo launcher e tente de novo, ou informe a pasta: instalar.bat -Pasta `"CAMINHO`""
    }
    $destino = Join-Path $Pasta "mods"
    Write-Host "Pasta dos mods: $destino`n"
    if (ModsEmUso) { throw "Os mods estão em uso." }

    $temp = Join-Path ([IO.Path]::GetTempPath()) ("mods-" + [guid]::NewGuid().ToString("N"))
    New-Item -ItemType Directory -Path $temp | Out-Null

    # Mods que já vêm na pasta "mods" do repositório.
    $extras = Join-Path $PSScriptRoot "mods"
    $locais = @()
    if (Test-Path -LiteralPath $extras) { $locais = @(Get-ChildItem -LiteralPath $extras -Filter "*.jar" -File) }

    # 1. Junta e confere tudo antes de mexer na pasta do jogo. Só baixa o que não vier no repositório.
    $novos = @()
    foreach ($mod in $lista.mods) {
        $local = @($locais | Where-Object { $_.Name -like $mod.arquivo })
        if ($local.Count -gt 1) { throw "$($mod.nome): há mais de uma versão na pasta mods do repositório. Deixe só uma." }
        if ($local.Count -eq 1) {
            $novos += [pscustomobject]@{ Nome = $local[0].Name; Origem = $local[0].FullName; Padrao = $mod.arquivo }
            continue
        }
        $versao = Invoke-RestMethod -Uri "$Api/version/$($mod.id)" -UserAgent "instalador-mods-servidor"
        if (($versao.game_versions -notcontains $lista.minecraft) -or ($versao.loaders -notcontains $lista.loader)) {
            throw "$($mod.nome): essa versão não é para $($lista.loader) $($lista.minecraft). Corrija o id em mods.json."
        }
        $info = @($versao.files | Where-Object { $_.primary })[0]
        if (-not $info) { $info = @($versao.files)[0] }
        $nome = [IO.Path]::GetFileName($info.filename)
        if ($nome -notlike $mod.arquivo) {
            throw "$($mod.nome): o arquivo baixado ($nome) não combina com '$($mod.arquivo)' em mods.json."
        }
        # Já tem exatamente este arquivo: não baixa nem mexe.
        $atual = Join-Path $destino $nome
        if ((Test-Path -LiteralPath $atual -PathType Leaf) -and (Get-FileHash -LiteralPath $atual -Algorithm SHA512).Hash -eq $info.hashes.sha512) {
            Write-Host "Já está certo: $($mod.nome)"
            $novos += [pscustomobject]@{ Nome = $nome; Origem = $atual; Padrao = $mod.arquivo }
            continue
        }
        Write-Host "Baixando $($mod.nome)..."
        $baixado = Join-Path $temp $nome
        Invoke-WebRequest -Uri $info.url -OutFile $baixado -UseBasicParsing -UserAgent "instalador-mods-servidor"
        if ((Get-FileHash -LiteralPath $baixado -Algorithm SHA512).Hash -ne $info.hashes.sha512) {
            throw "$($mod.nome): o download veio corrompido. Rode de novo."
        }
        $novos += [pscustomobject]@{ Nome = $nome; Origem = $baixado; Padrao = $mod.arquivo }
    }

    # Telemetria do PC: só entra para quem disser que sim. Não responder conta como não.
    $telemetria = @(Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot "telemetria") -Filter "*.jar" -File -ErrorAction SilentlyContinue | Sort-Object Name -Descending)[0]
    if ($telemetria) {
        $tinha = Test-Path -Path (Join-Path $destino "pc-do-jogador-*.jar")
        Write-Host "`nTELEMETRIA DO PC (opcional)" -ForegroundColor Cyan
        Write-Host "Enquanto você joga neste servidor, o jogo manda para o painel dos seus amigos:"
        Write-Host "  temperatura, uso do processador, da placa de vídeo, da memória e do disco do jogo, se está na tomada, FPS e modelo do processador."
        Write-Host "Só com o jogo aberto e só neste servidor. Não vê arquivos, programas, senhas nem o que você faz no PC."
        Write-Host "Para ler a temperatura do processador, o S também instala dois programas livres:"
        Write-Host "  LibreHardwareMonitor, que lê os sensores, e PawnIO, o driver que ele usa."
        Write-Host "O medidor só liga com o jogo aberto e aparece ao lado do relógio."
        Write-Host "O Windows pede permissão de administrador uma vez. Se você recusar, o resto da telemetria funciona igual."
        Write-Host "Para desligar, rode este comando de novo e responda N."
        $padrao = if ($tinha) { "já está ligada; Enter mantém como está" } else { "Enter = não" }
        $resposta = Perguntar "Ligar? S ou N ($padrao)"
        $disseSim = $resposta -match '^(s|sim|y|yes)$'
        if ($disseSim -or ($resposta -eq "" -and $tinha)) {
            $novos += [pscustomobject]@{ Nome = $telemetria.Name; Origem = $telemetria.FullName; Padrao = "pc-do-jogador-*.jar" }
            Write-Host "Telemetria: ligada.`n"

            # Sem isto, o Windows não conta a temperatura do processador, ou conta um número fixo que não é dela.
            $medidor = Test-Path -LiteralPath (Join-Path $env:ProgramFiles "Temperatura do Minecraft\LibreHardwareMonitor.exe")
            if ($medidor) { Write-Host "Medidor de temperatura: já instalado.`n" }
            elseif ($disseSim) {
                # Um erro aqui não atrapalha os mods.
                try {
                    Write-Host "Baixando o medidor de temperatura. Depois o Windows vai pedir permissão."
                    $zipLhm = Join-Path $temp "lhm.zip"
                    $driverPawn = Join-Path $temp "PawnIO_setup.exe"
                    Invoke-WebRequest -Uri "https://github.com/LibreHardwareMonitor/LibreHardwareMonitor/releases/download/v0.9.6/LibreHardwareMonitor.zip" -OutFile $zipLhm -UseBasicParsing
                    Invoke-WebRequest -Uri "https://raw.githubusercontent.com/LibreHardwareMonitor/LibreHardwareMonitor/v0.9.6/LibreHardwareMonitor/Resources/PawnIO_setup.exe" -OutFile $driverPawn -UseBasicParsing
                    $r = Administrar "-Zip `"$zipLhm`" -Driver `"$driverPawn`" -Usuario `"$([Security.Principal.WindowsIdentity]::GetCurrent().Name)`""
                    if ($r -eq "ok") { Write-Host "Medidor de temperatura: instalado.`n" -ForegroundColor Green }
                    else { Write-Host "O medidor não instalou: $r`nO resto continua normal.`n" -ForegroundColor Yellow }
                }
                catch { Write-Host "O medidor não instalou: $($_.Exception.Message)`nO resto continua normal.`n" -ForegroundColor Yellow }
            }
            else { Write-Host "Medidor de temperatura: não instalado. Para instalar, rode de novo e responda S.`n" }
        }
        else {
            Write-Host "Telemetria: desligada.`n"
            if (Test-Path -LiteralPath (Join-Path $env:ProgramFiles "Temperatura do Minecraft")) {
                Write-Host "Tirando o medidor de temperatura. O Windows vai pedir permissão."
                try { $r = Administrar "-Tirar" } catch { $r = $_.Exception.Message }
                if ($r -eq "ok") { Write-Host "Medidor tirado. O driver PawnIO fica em Aplicativos Instalados, porque outro programa pode usar.`n" }
                else { Write-Host "Não consegui tirar o medidor: $r`n" -ForegroundColor Yellow }
            }
        }
    }

    # Outros .jar do repositório que não estão em mods.json.
    foreach ($jar in $locais) {
        if (@($novos | Where-Object { $_.Nome -eq $jar.Name }).Count -eq 0) {
            $novos += [pscustomobject]@{ Nome = $jar.Name; Origem = $jar.FullName; Padrao = $jar.Name }
        }
    }

    # Perfil oficial do Fabric Loader. O launcher baixa o resto ao abrir essa versão.
    $perfil = "fabric-loader-$($lista.fabric_loader)-$($lista.minecraft)"
    Write-Host "Baixando Fabric Loader $($lista.fabric_loader)..."
    $perfilBaixado = Join-Path $temp "$perfil.json"
    Invoke-WebRequest -Uri "$FabricMeta/versions/loader/$($lista.minecraft)/$($lista.fabric_loader)/profile/json" -OutFile $perfilBaixado -UseBasicParsing -UserAgent "instalador-mods-servidor"
    if ((Get-Content -LiteralPath $perfilBaixado -Raw -Encoding UTF8 | ConvertFrom-Json).id -ne $perfil) {
        throw "Fabric Loader: o download veio errado. Rode de novo."
    }

    # 2. Deixa a pasta mods igual à do servidor. O que sobrar é guardado, nunca apagado.
    New-Item -ItemType Directory -Path $destino -Force | Out-Null
    $antigos = Join-Path (Join-Path $Pasta "mods-antigos") (Get-Date -Format "yyyy-MM-dd_HH-mm-ss")
    $trocados = @()
    $deFora = @()
    foreach ($velho in @(Get-ChildItem -LiteralPath $destino -Filter "*.jar" -File)) {
        if ($novos.Nome -contains $velho.Name) { continue }
        New-Item -ItemType Directory -Path $antigos -Force | Out-Null
        Move-Item -LiteralPath $velho.FullName -Destination $antigos
        if (@($novos | Where-Object { $velho.Name -like $_.Padrao }).Count -gt 0) { $trocados += $velho.Name }
        elseif ($velho.Name -notlike "pc-do-jogador-*.jar") { $deFora += $velho.Name }
    }
    $instalados = 0
    foreach ($novo in $novos) {
        $final = Join-Path $destino $novo.Nome
        if ($novo.Origem -eq $final) { continue }
        if ((Test-Path -LiteralPath $final -PathType Leaf) -and (Get-FileHash -LiteralPath $final).Hash -eq (Get-FileHash -LiteralPath $novo.Origem).Hash) { continue }
        Copy-Item -LiteralPath $novo.Origem -Destination $final -Force
        $instalados++
    }

    # Liga os pacotes de recursos dos mods, sem mexer nas outras opções do jogo.
    $opcoes = Join-Path $Pasta "options.txt"
    if (Test-Path -LiteralPath $opcoes) {
        $utf8 = New-Object System.Text.UTF8Encoding($false)
        $linhas = @([IO.File]::ReadAllLines($opcoes, $utf8))
        $achou = $false
        $mudou = $false
        for ($i = 0; $i -lt $linhas.Count; $i++) {
            if ($linhas[$i] -notmatch '^resourcePacks:\[.*\]\s*$') { continue }
            $achou = $true
            foreach ($pacote in $lista.pacotes_de_recursos) {
                if ($linhas[$i].Contains("`"$pacote`"")) { continue }
                $antes = $linhas[$i].TrimEnd()
                $antes = $antes.Substring(0, $antes.Length - 1)
                $virgula = if ($antes.EndsWith("[")) { "" } else { "," }
                $linhas[$i] = "$antes$virgula`"$pacote`"]"
                $mudou = $true
            }
        }
        if (-not $achou) {
            $todos = @("vanilla") + @($lista.pacotes_de_recursos)
            $linhas += "resourcePacks:[" + (($todos | ForEach-Object { "`"$_`"" }) -join ",") + "]"
            $mudou = $true
        }
        if ($mudou) {
            [IO.File]::WriteAllLines($opcoes, [string[]]$linhas, $utf8)
            Write-Host "Pacotes de recursos ligados (Continuity e Punchy)."
        }
    }
    else {
        Write-Host "Abra o jogo uma vez e rode de novo para ligar os pacotes do Continuity e do Punchy." -ForegroundColor Yellow
    }

    # Luz dinâmica no modo leve. O padrão do mod é "fancy", que derruba o FPS.
    $luz = Join-Path (Join-Path $Pasta "config") "lambdynlights.toml"
    $utf8Luz = New-Object System.Text.UTF8Encoding($false)
    $textoLuz = $null
    if (Test-Path -LiteralPath $luz) { $textoLuz = [IO.File]::ReadAllText($luz, $utf8Luz) }
    else {
        # Ainda não abriu o jogo com o mod: usa a configuração que vem dentro dele.
        $jarLuz = @(Get-ChildItem -LiteralPath $destino -Filter "lambdynamiclights-*.jar" -File)[0]
        if ($jarLuz) {
            Add-Type -AssemblyName System.IO.Compression.FileSystem
            $zip = [IO.Compression.ZipFile]::OpenRead($jarLuz.FullName)
            try {
                $item = $zip.GetEntry("lambdynlights.toml")
                if ($item) {
                    $leitor = New-Object IO.StreamReader($item.Open(), $utf8Luz)
                    try { $textoLuz = $leitor.ReadToEnd() } finally { $leitor.Dispose() }
                }
            }
            finally { $zip.Dispose() }
        }
    }
    if ($textoLuz -match '(?m)^mode\s*=\s*"fancy"') {
        New-Item -ItemType Directory -Path (Split-Path $luz) -Force | Out-Null
        [IO.File]::WriteAllText($luz, ($textoLuz -replace '(?m)^mode\s*=\s*"fancy"', 'mode = "fastest"'), $utf8Luz)
        Write-Host "Luz dinâmica no modo leve, para não derrubar o FPS."
    }

    # 3. Instala o Fabric Loader como uma versão nova, sem mexer nas que já existem.
    $pastaPerfil = Join-Path (Join-Path $Pasta "versions") $perfil
    New-Item -ItemType Directory -Path $pastaPerfil -Force | Out-Null
    Copy-Item -LiteralPath $perfilBaixado -Destination (Join-Path $pastaPerfil "$perfil.json") -Force

    Write-Host "`nPronto! Mods instalados: $($novos.Count) no total, $instalados novos ou atualizados." -ForegroundColor Green

    if ($trocados.Count -gt 0) {
        Write-Host "`
Versões trocadas pela do servidor:" -ForegroundColor Yellow
        $trocados | ForEach-Object { Write-Host "  - $_" }
    }
    if ($deFora.Count -gt 0) {
        Write-Host "`
ATENÇÃO: estes mods não são do servidor, então tirei da pasta mods:" -ForegroundColor Yellow
        $deFora | ForEach-Object { Write-Host "  - $_" }
    }
    if ($trocados.Count + $deFora.Count -gt 0) {
        Write-Host "`
Nada foi apagado. Está tudo guardado em:" -ForegroundColor Yellow
        Write-Host "  $antigos"
    }
    Write-Host "`nAgora feche e abra o launcher, escolha a versão:" -ForegroundColor Green
    Write-Host "  $perfil"
    Write-Host "e entre no servidor."
}
catch {
    Write-Host "`nNÃO DEU CERTO:" -ForegroundColor Red
    if ($destino -and (ModsEmUso)) {
        Write-Host "O Minecraft está aberto. Enquanto ele usa os mods, o Windows não deixa trocar."
        Write-Host "`nCOMO RESOLVER:" -ForegroundColor Yellow
        Write-Host "  1. Feche o Minecraft e o launcher."
        Write-Host "  2. Rode o comando de novo."
        Write-Host "Se o erro continuar, o jogo ficou rodando escondido:"
        Write-Host "  aperte Ctrl+Shift+Esc, procure por Java, OpenJDK ou javaw, clique em Finalizar tarefa e rode de novo."
        Write-Host "Nada foi apagado."
        exit 1
    }
    Write-Host $_.Exception.Message
    Write-Host "`nConfira se a internet está funcionando e rode de novo."
    exit 1
}
finally {
    if ($temp -and (Test-Path -LiteralPath $temp)) { Remove-Item -LiteralPath $temp -Recurse -Force }
}
