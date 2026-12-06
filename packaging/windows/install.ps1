#Requires -Version 5.1
<#
    科贸生活 Windows 便携包安装脚本（docs/windows.md §2「安装与卸载」）。

    完成五件事：
      1. 结束正在运行的旧实例；
      2. 复制程序、卸载脚本与说明到 %LOCALAPPDATA%\Programs\Kemaolife\；
      3. 创建开始菜单快捷方式，并按用户选择创建桌面快捷方式（交互默认创建）；
      4. 注册当前用户范围的 Windows「已安装的应用 / 卸载程序」条目（无需管理员权限）；
      5. 以普通方式启动一次程序（显示主窗口）。

    刻意不写自启项：自启只由「设置」页点击「保存」时写入（该项默认勾选），保证注册表里的
    路径与 os.Executable() 一致；脚本代写会和用户后来开关设置打架。
#>
[CmdletBinding()]
param(
    [switch]$NoLaunch,
    [switch]$DesktopShortcut,
    [switch]$NoDesktopShortcut
)

$ErrorActionPreference = 'Stop'

if ($DesktopShortcut -and $NoDesktopShortcut) {
    throw '不能同时指定 -DesktopShortcut 和 -NoDesktopShortcut。'
}

$AppName         = '科贸生活'
$Publisher       = 'EchoPing07'
$ProjectUrl      = 'https://github.com/EchoPing07/kemaolife'
$ExeName         = 'kemaolife-desktop.exe'
$ProcessName     = 'kemaolife-desktop'
$InstallDir      = Join-Path $env:LOCALAPPDATA 'Programs\Kemaolife'
$DataDir         = Join-Path $env:LOCALAPPDATA 'Kemaolife'
$UninstallRegKey = 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\KemaolifeDesktop'
$SrcDir          = $PSScriptRoot
$SrcExe          = Join-Path $SrcDir $ExeName

function Write-Step([string]$Message) {
    Write-Host "  $Message"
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

function Get-StartMenuProgramsDir {
    $dir = [Environment]::GetFolderPath('Programs')
    if ([string]::IsNullOrWhiteSpace($dir)) {
        $dir = Join-Path $env:APPDATA 'Microsoft\Windows\Start Menu\Programs'
    }
    return $dir
}

function Get-DesktopDir {
    $dir = [Environment]::GetFolderPath('Desktop')
    if ([string]::IsNullOrWhiteSpace($dir)) {
        $dir = Join-Path $env:USERPROFILE 'Desktop'
    }
    return $dir
}

function Copy-FileIfDifferent([string]$Source, [string]$Destination) {
    $srcFull = [IO.Path]::GetFullPath($Source)
    $dstFull = [IO.Path]::GetFullPath($Destination)
    if ($srcFull.Equals($dstFull, [StringComparison]::OrdinalIgnoreCase)) {
        return
    }
    Copy-Item -LiteralPath $Source -Destination $Destination -Force
}

function New-AppShortcut(
    [string]$ShortcutPath,
    [string]$TargetPath,
    [string]$WorkingDirectory,
    [string]$Description
) {
    $parent = Split-Path -Path $ShortcutPath -Parent
    if (-not (Test-Path -LiteralPath $parent)) {
        New-Item -ItemType Directory -Path $parent -Force | Out-Null
    }
    $shell = $null
    try {
        $shell = New-Object -ComObject WScript.Shell
        $link = $shell.CreateShortcut($ShortcutPath)
        $link.TargetPath = $TargetPath
        $link.WorkingDirectory = $WorkingDirectory
        $link.Description = $Description
        $link.IconLocation = "$TargetPath,0"
        $link.Save()
    } finally {
        if ($null -ne $shell) {
            try { [void][Runtime.InteropServices.Marshal]::ReleaseComObject($shell) } catch { }
        }
    }
}

function Update-ShellIconCache {
    try {
        if (-not ('KemaolifeShellNotify' -as [type])) {
            Add-Type -TypeDefinition @'
using System;
using System.Runtime.InteropServices;
public static class KemaolifeShellNotify {
    [DllImport("shell32.dll")]
    public static extern void SHChangeNotify(uint wEventId, uint uFlags, IntPtr dwItem1, IntPtr dwItem2);
}
'@ -ErrorAction Stop
        }
        # SHCNE_ASSOCCHANGED (0x08000000), SHCNF_IDLIST (0x0000): 通知资源管理器刷新快捷方式与 exe 图标缓存。
        [KemaolifeShellNotify]::SHChangeNotify(0x08000000, 0, [IntPtr]::Zero, [IntPtr]::Zero)
    } catch { }
}

function Stop-RunningDesktop {
    $procs = @(Get-Process -Name $ProcessName -ErrorAction SilentlyContinue)
    if ($procs.Count -eq 0) { return }
    Write-Step "检测到正在运行的 $AppName，先结束进程（运行中的 exe 无法覆盖）"
    foreach ($p in $procs) {
        try { $p.CloseMainWindow() | Out-Null } catch { }
    }
    Start-Sleep -Milliseconds 800
    $left = @(Get-Process -Name $ProcessName -ErrorAction SilentlyContinue)
    if ($left.Count -gt 0) {
        foreach ($p in $left) {
            try { Stop-Process -Id $p.Id -Force -ErrorAction Stop } catch { }
        }
        Start-Sleep -Milliseconds 500
    }
}

function Register-UninstallEntry([string]$TargetExe, [string]$InstalledUninstallPs1) {
    $totalBytes = 0L
    foreach ($item in @(Get-ChildItem -LiteralPath $InstallDir -File -ErrorAction SilentlyContinue)) {
        $totalBytes += $item.Length
    }
    $estimatedKB = [int][Math]::Max(1, [Math]::Ceiling($totalBytes / 1024.0))

    $uninstallCmd = "powershell.exe -NoProfile -ExecutionPolicy Bypass -File `"$InstalledUninstallPs1`" -PauseOnExit"
    $quietUninstallCmd = "powershell.exe -NoProfile -ExecutionPolicy Bypass -File `"$InstalledUninstallPs1`" -Quiet"

    if (-not (Test-Path -LiteralPath $UninstallRegKey)) {
        New-Item -Path $UninstallRegKey -Force | Out-Null
    }

    Set-ItemProperty -Path $UninstallRegKey -Name 'DisplayName'          -Value $AppName            -Type String
    Set-ItemProperty -Path $UninstallRegKey -Name 'Publisher'            -Value $Publisher          -Type String
    Set-ItemProperty -Path $UninstallRegKey -Name 'DisplayIcon'          -Value "$TargetExe,0"      -Type String
    Set-ItemProperty -Path $UninstallRegKey -Name 'InstallLocation'      -Value $InstallDir         -Type String
    Set-ItemProperty -Path $UninstallRegKey -Name 'InstallDate'          -Value (Get-Date -Format 'yyyyMMdd') -Type String
    Set-ItemProperty -Path $UninstallRegKey -Name 'URLInfoAbout'         -Value $ProjectUrl         -Type String
    Set-ItemProperty -Path $UninstallRegKey -Name 'UninstallString'      -Value $uninstallCmd       -Type String
    Set-ItemProperty -Path $UninstallRegKey -Name 'QuietUninstallString' -Value $quietUninstallCmd  -Type String
    Set-ItemProperty -Path $UninstallRegKey -Name 'EstimatedSize'        -Value $estimatedKB        -Type DWord
    Set-ItemProperty -Path $UninstallRegKey -Name 'NoModify'             -Value 1                   -Type DWord
    Set-ItemProperty -Path $UninstallRegKey -Name 'NoRepair'             -Value 1                   -Type DWord

    try {
        $verInfo = (Get-Item -LiteralPath $TargetExe).VersionInfo
        $displayVersion = if (-not [string]::IsNullOrWhiteSpace($verInfo.ProductVersion)) {
            $verInfo.ProductVersion.Trim()
        } elseif (-not [string]::IsNullOrWhiteSpace($verInfo.FileVersion)) {
            $verInfo.FileVersion.Trim()
        } else {
            ''
        }
        if ($displayVersion -ne '') {
            Set-ItemProperty -Path $UninstallRegKey -Name 'DisplayVersion' -Value $displayVersion -Type String
        }
    } catch { }
}

Write-Host ""
Write-Host "$AppName 安装" -ForegroundColor Cyan
Write-Host ""

if (-not (Test-Path -LiteralPath $SrcExe)) {
    throw "找不到 $ExeName。请把本脚本与 $ExeName 解压到同一个目录后再运行。"
}

Stop-RunningDesktop

Write-Step "安装目录：$InstallDir"
if (-not (Test-Path -LiteralPath $InstallDir)) {
    New-Item -ItemType Directory -Path $InstallDir -Force | Out-Null
}

$targetExe = Join-Path $InstallDir $ExeName
Copy-FileIfDifferent -Source $SrcExe -Destination $targetExe

# 把卸载脚本与说明一并复制到安装目录，用户删掉下载压缩包后仍可正常卸载。
foreach ($extra in @('uninstall.bat', 'uninstall.ps1', 'LICENSE', 'INSTALL.txt')) {
    $src = Join-Path $SrcDir $extra
    if (Test-Path -LiteralPath $src) {
        Copy-FileIfDifferent -Source $src -Destination (Join-Path $InstallDir $extra)
    }
}

# 开始菜单快捷方式：放在 Programs 根下，Windows 搜索能直接搜到。
$startMenuShortcut = Join-Path (Get-StartMenuProgramsDir) ($AppName + '.lnk')
try {
    New-AppShortcut -ShortcutPath $startMenuShortcut -TargetPath $targetExe -WorkingDirectory $InstallDir -Description $AppName
    Write-Step "已创建开始菜单快捷方式：$startMenuShortcut"
} catch {
    Write-Warning "创建开始菜单快捷方式失败（不影响使用，可直接运行 $targetExe）：$($_.Exception.Message)"
}

# 桌面快捷方式：交互模式默认创建（回车即创建），也支持 -DesktopShortcut / -NoDesktopShortcut。
$createDesktopShortcut = $true
if ($NoDesktopShortcut) {
    $createDesktopShortcut = $false
} elseif ($DesktopShortcut) {
    $createDesktopShortcut = $true
} elseif (Test-Interactive) {
    $createDesktopShortcut = Read-YesNo -Prompt '是否创建桌面快捷方式？' -Default $true
}

if ($createDesktopShortcut) {
    $desktopShortcutPath = Join-Path (Get-DesktopDir) ($AppName + '.lnk')
    try {
        New-AppShortcut -ShortcutPath $desktopShortcutPath -TargetPath $targetExe -WorkingDirectory $InstallDir -Description $AppName
        Write-Step "已创建桌面快捷方式：$desktopShortcutPath"
    } catch {
        Write-Warning "创建桌面快捷方式失败（不影响使用）：$($_.Exception.Message)"
    }
} else {
    Write-Step "已跳过桌面快捷方式"
}

# 注册 Windows「设置 → 应用 → 已安装的应用」/ 控制面板卸载项（仅当前用户，无需管理员权限）。
$installedUninstallPs1 = Join-Path $InstallDir 'uninstall.ps1'
if (Test-Path -LiteralPath $installedUninstallPs1) {
    try {
        Register-UninstallEntry -TargetExe $targetExe -InstalledUninstallPs1 $installedUninstallPs1
        Write-Step "已注册系统卸载项（Windows 设置 → 应用 → 已安装的应用）"
    } catch {
        Write-Warning "注册系统卸载项失败（仍可运行安装目录下的 uninstall.bat 卸载）：$($_.Exception.Message)"
    }
} else {
    Write-Warning "未找到 uninstall.ps1，已跳过系统卸载项注册。"
}

Update-ShellIconCache

Write-Host ""
Write-Host "安装完成。" -ForegroundColor Green
Write-Host ""
Write-Host "  - 程序位置：$targetExe"
Write-Host "  - 配置目录：$DataDir（学号与密码经 Windows DPAPI 加密）"
Write-Host "  - 开机自启：「设置」页里「开机登录时自启动」默认勾选，点击「保存」后写入注册表"
Write-Host "  - 卸载方式：在 Windows「设置 → 应用 → 已安装的应用」卸载，或运行 $InstallDir\uninstall.bat"
Write-Host ""
Write-Host "提示：关闭主窗口会隐藏到系统托盘，点击托盘图标可重新打开；完全退出请右键托盘图标选「退出」。"
Write-Host ""

if (-not $NoLaunch) {
    Start-Process -FilePath $targetExe -WorkingDirectory $InstallDir
    Write-Step "已启动 $AppName。"
}
