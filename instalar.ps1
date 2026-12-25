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

try {
    $lista = Get-Content -LiteralPath (Join-Path $PSScriptRoot "mods.json") -Raw -Encoding UTF8 | ConvertFrom-Json

    if (-not $Pasta) { $Pasta = Join-Path $env:APPDATA ".minecraft" }
    if (-not (Test-Path -LiteralPath $Pasta -PathType Container)) {
        throw "Não achei a pasta do Minecraft em: $Pasta`nAbra o jogo uma vez pelo launcher e tente de novo, ou informe a pasta: instalar.bat -Pasta `"CAMINHO`""
    }
    $destino = Join-Path $Pasta "mods"
    Write-Host "Pasta dos mods: $destino`n"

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
        Write-Host "Baixando $($mod.nome)..."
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
        $baixado = Join-Path $temp $nome
        Invoke-WebRequest -Uri $info.url -OutFile $baixado -UseBasicParsing -UserAgent "instalador-mods-servidor"
        if ((Get-FileHash -LiteralPath $baixado -Algorithm SHA512).Hash -ne $info.hashes.sha512) {
            throw "$($mod.nome): o download veio corrompido. Rode de novo."
        }
        $novos += [pscustomobject]@{ Nome = $nome; Origem = $baixado; Padrao = $mod.arquivo }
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

    # 2. Guarda versões antigas dos mesmos mods (não apaga nada) e copia as novas.
    New-Item -ItemType Directory -Path $destino -Force | Out-Null
    $antigos = Join-Path $Pasta ("mods-antigos\" + (Get-Date -Format "yyyy-MM-dd_HH-mm-ss"))
    foreach ($novo in $novos) {
        foreach ($velho in Get-ChildItem -LiteralPath $destino -File | Where-Object { $_.Name -like $novo.Padrao -and $_.Name -ne $novo.Nome }) {
            New-Item -ItemType Directory -Path $antigos -Force | Out-Null
            Move-Item -LiteralPath $velho.FullName -Destination $antigos
            Write-Host "Versão antiga guardada em mods-antigos: $($velho.Name)"
        }
        Copy-Item -LiteralPath $novo.Origem -Destination (Join-Path $destino $novo.Nome) -Force
    }

    # Guarda também os mods que saíram da lista.
    foreach ($padrao in $lista.retirados) {
        foreach ($velho in Get-ChildItem -LiteralPath $destino -File | Where-Object { $_.Name -like $padrao }) {
            New-Item -ItemType Directory -Path $antigos -Force | Out-Null
            Move-Item -LiteralPath $velho.FullName -Destination $antigos
            Write-Host "Mod que saiu da lista, guardado em mods-antigos: $($velho.Name)"
        }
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

    # 3. Instala o Fabric Loader como uma versão nova, sem mexer nas que já existem.
    $pastaPerfil = Join-Path (Join-Path $Pasta "versions") $perfil
    New-Item -ItemType Directory -Path $pastaPerfil -Force | Out-Null
    Copy-Item -LiteralPath $perfilBaixado -Destination (Join-Path $pastaPerfil "$perfil.json") -Force

    Write-Host "`nPronto! Mods instalados:" -ForegroundColor Green
    $novos | ForEach-Object { Write-Host "  - $($_.Nome)" }

    $outros = @(Get-ChildItem -LiteralPath $destino -Filter "*.jar" -File | Where-Object { $novos.Nome -notcontains $_.Name })
    if ($outros.Count -gt 0) {
        Write-Host "`nVocê já tinha outros mods, e não mexi neles. Se o jogo não abrir, desconfie destes:" -ForegroundColor Yellow
        $outros | ForEach-Object { Write-Host "  - $($_.Name)" }
    }
    Write-Host "`nAgora feche e abra o launcher, escolha a versão:" -ForegroundColor Green
    Write-Host "  $perfil"
    Write-Host "e entre no servidor."
}
catch {
    Write-Host "`nNÃO DEU CERTO:" -ForegroundColor Red
    Write-Host $_.Exception.Message
    Write-Host "`nConfira se o Minecraft está fechado e se a internet está funcionando."
    exit 1
}
finally {
    if ($temp -and (Test-Path -LiteralPath $temp)) { Remove-Item -LiteralPath $temp -Recurse -Force }
}
