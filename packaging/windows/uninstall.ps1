#Requires -Version 5.1
<#
    科贸生活 Windows 便携包卸载脚本（docs/windows.md §2「安装与卸载」）。

    清理进程、开机自启项、开始菜单与桌面快捷方式、Windows 系统卸载注册表项与安装目录；
    若存在配置目录 %LOCALAPPDATA%\Kemaolife\（含 DPAPI 加密的学号、教务密码、校园网凭据与课表缓存），
    交互模式下询问是否一并删除（默认保留，防止误删凭据）；也支持 -KeepData / -RemoveData / -Quiet 参数。
#>
[CmdletBinding()]
param(
    [switch]$KeepData,
    [switch]$RemoveData,
    [switch]$Quiet,
    [switch]$PauseOnExit
)

$ErrorActionPreference = 'Stop'

$AppName         = '科贸生活'
$ExeName         = 'kemaolife-desktop.exe'
$ProcessName     = 'kemaolife-desktop'
$InstallDir      = Join-Path $env:LOCALAPPDATA 'Programs\Kemaolife'
$DataDir         = Join-Path $env:LOCALAPPDATA 'Kemaolife'
$RunValue        = 'KemaolifeDesktop'
$RunKey          = 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Run'
$UninstallRegKey = 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\KemaolifeDesktop'

# 先切离安装目录，避免从 %LOCALAPPDATA%\Programs\Kemaolife\ 启动时占用目录句柄导致无法自删。
try {
    Set-Location -LiteralPath $env:TEMP
} catch { }

function Write-Step([string]$Message) {
    if (-not $Quiet) {
        Write-Host "  $Message"
    }
}

function Test-Interactive {
    if (-not [Environment]::UserInteractive) { return $false }
    try {
        if ([Console]::IsInputRedirected) { return $false }
    } catch {
        return $false
    }
    return $true
}

function Read-YesNo([string]$Prompt, [bool]$Default) {
    $hint = if ($Default) { '[Y/n]' } else { '[y/N]' }
    while ($true) {
        $ans = Read-Host "  $Prompt $hint"
        if ($null -eq $ans) { return $Default }
        $ans = $ans.Trim().ToLowerInvariant()
        if ($ans -eq '') { return $Default }
        if ($ans -in @('y', 'yes')) { return $true }
        if ($ans -in @('n', 'no')) { return $false }
        Write-Host '  请输入 y 或 n，或直接回车使用默认选项。'
    }
}

function Remove-Shortcuts([string[]]$CandidateDirs, [string]$Label) {
    $seen = New-Object 'System.Collections.Generic.HashSet[string]' ([StringComparer]::OrdinalIgnoreCase)
    foreach ($dir in $CandidateDirs) {
        if ([string]::IsNullOrWhiteSpace($dir)) { continue }
        $shortcut = Join-Path $dir ($AppName + '.lnk')
        $fullPath = [IO.Path]::GetFullPath($shortcut)
        if (-not $seen.Add($fullPath)) { continue }
        if (Test-Path -LiteralPath $fullPath) {
            try {
                Remove-Item -LiteralPath $fullPath -Force
                Write-Step "已删除${Label}：$fullPath"
            } catch {
                Write-Warning "删除${Label}失败（$fullPath）：$($_.Exception.Message)"
            }
        }
    }
}

$exitCode = 0
$shouldPause = ($PauseOnExit -or ($env:KEMAOLIFE_UNINSTALL_PAUSE -eq '1')) -and (-not $Quiet)

try {
    if ($KeepData -and $RemoveData) {
        throw '不能同时指定 -KeepData 和 -RemoveData。'
    }

    if (-not $Quiet) {
        Write-Host ""
        Write-Host "$AppName 卸载" -ForegroundColor Cyan
        Write-Host ""
    }

    # 1. 结束进程：不结束就删不掉 exe，也会留下一个指向空目录的托盘图标。
    $procs = @(Get-Process -Name $ProcessName -ErrorAction SilentlyContinue)
    if ($procs.Count -gt 0) {
        Write-Step "结束正在运行的 $AppName"
        foreach ($p in $procs) {
            try { $p.CloseMainWindow() | Out-Null } catch { }
        }
        Start-Sleep -Milliseconds 800
        $left = @(Get-Process -Name $ProcessName -ErrorAction SilentlyContinue)
        foreach ($p in $left) {
            try { Stop-Process -Id $p.Id -Force -ErrorAction Stop } catch { }
        }
        Start-Sleep -Milliseconds 500
    }

    # 2. 自启项：程序被删掉后这条注册表项会变成每次登录都静默失败的死项，必须清掉。
    try {
        if (Get-ItemProperty -Path $RunKey -Name $RunValue -ErrorAction SilentlyContinue) {
            Remove-ItemProperty -Path $RunKey -Name $RunValue -Force
            Write-Step "已删除开机自启项 $RunValue"
        }
    } catch {
        Write-Warning "删除开机自启项失败：$($_.Exception.Message)"
    }

    # 3. 开始菜单与桌面快捷方式（同时兼容 OneDrive 等 Shell Folder 重定向）。
    Remove-Shortcuts -CandidateDirs @(
        [Environment]::GetFolderPath('Programs'),
        (Join-Path $env:APPDATA 'Microsoft\Windows\Start Menu\Programs')
    ) -Label '开始菜单快捷方式'

    Remove-Shortcuts -CandidateDirs @(
        [Environment]::GetFolderPath('Desktop'),
        (Join-Path $env:USERPROFILE 'Desktop')
    ) -Label '桌面快捷方式'

    # 4. Windows 系统「已安装的应用 / 卸载程序」注册表项。
    try {
        if (Test-Path -LiteralPath $UninstallRegKey) {
            Remove-Item -Path $UninstallRegKey -Recurse -Force
            Write-Step "已删除系统卸载项"
        }
    } catch {
        Write-Warning "删除系统卸载项失败：$($_.Exception.Message)"
    }

    # 5. 安装目录（只删安装复制到固定目录的那份，不动下载目录里的原始包）。
    if (Test-Path -LiteralPath $InstallDir) {
        $exe = Join-Path $InstallDir $ExeName
        if (Test-Path -LiteralPath $exe) {
            try {
                Remove-Item -LiteralPath $exe -Force
            } catch {
                throw "无法删除 $exe，请确认托盘图标已退出后重试：$($_.Exception.Message)"
            }
        }
        try {
            Remove-Item -LiteralPath $InstallDir -Recurse -Force
            Write-Step "已删除安装目录：$InstallDir"
        } catch {
            Write-Warning "未能完全删除安装目录（可能有文件正被占用，可稍后手动删除 $InstallDir）：$($_.Exception.Message)"
        }
    }

    # 6. 配置与凭据目录：交互询问是否一并删除（默认保留），静默模式默认保留。
    $dataRemoved = $false
    $dataExists = Test-Path -LiteralPath $DataDir
    if ($dataExists) {
        $shouldRemoveData = $false
        if ($RemoveData) {
            $shouldRemoveData = $true
        } elseif ($KeepData -or $Quiet) {
            $shouldRemoveData = $false
        } elseif (Test-Interactive) {
            Write-Host ""
            Write-Host "  检测到配置目录：$DataDir"
            Write-Host "  （含 DPAPI 加密的学号、教务密码、校园网凭据与课表缓存）"
            $shouldRemoveData = Read-YesNo -Prompt '是否一并删除上述配置目录与凭据？' -Default $false
        }

        if ($shouldRemoveData) {
            try {
                Remove-Item -LiteralPath $DataDir -Recurse -Force
                $dataRemoved = $true
                Write-Step "已删除配置目录：$DataDir"
            } catch {
                Write-Warning "删除配置目录失败（可手动删除 $DataDir）：$($_.Exception.Message)"
            }
        }
    }

    if (-not $Quiet) {
        Write-Host ""
        Write-Host "卸载完成。" -ForegroundColor Green
        Write-Host ""
        if ($dataRemoved) {
            Write-Host "配置目录与加密凭据已一并删除。"
        } elseif ($dataExists) {
            Write-Host "配置目录已保留：$DataDir"
            Write-Host "（含 DPAPI 加密的学号与凭据，重装后可直接沿用；不需要时可手动删除。）"
        }
        Write-Host ""
    }
} catch {
    $exitCode = 1
    if (-not $Quiet) {
        Write-Host ""
        Write-Host "卸载失败：$($_.Exception.Message)" -ForegroundColor Red
        Write-Host ""
    } else {
        Write-Error $_.Exception.Message
    }
} finally {
    if ($shouldPause -and (Test-Interactive)) {
        [void](Read-Host '按 Enter 键关闭窗口')
    }
}

exit $exitCode
