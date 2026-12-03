# Generates the branded images used by the Inno Setup wizard.
# Inno picks wizard-light.png in light mode and wizard.png in dark mode.
# Run after the app icon changes: powershell -File generate-assets.ps1
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$scriptDir = $PSScriptRoot
$iconPath = Join-Path $scriptDir '..\..\appicon.png'
$outDir = Join-Path $scriptDir 'assets'
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

function New-WizardPanel {
  param(
    [Parameter(Mandatory=$true)][bool]$Dark,
    [Parameter(Mandatory=$true)][string]$OutPath
  )

  $w = 328
  $h = 628
  $bmp = New-Object System.Drawing.Bitmap($w, $h)
  $g = [System.Drawing.Graphics]::FromImage($bmp)
  $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
  $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
  $g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
  $g.TextRenderingHint = [System.Drawing.Text.TextRenderingHint]::AntiAliasGridFit

  if ($Dark) {
    $bgTop = [System.Drawing.Color]::FromArgb(255, 31, 31, 34)
    $bgBottom = [System.Drawing.Color]::FromArgb(255, 19, 19, 21)
    $titleColor = [System.Drawing.Color]::FromArgb(255, 245, 246, 255)
    $subColor = [System.Drawing.Color]::FromArgb(255, 193, 198, 215)
    $accent = [System.Drawing.Color]::FromArgb(255, 46, 131, 255)
    $glowAlpha = 44
  } else {
    $bgTop = [System.Drawing.Color]::FromArgb(255, 250, 248, 249)
    $bgBottom = [System.Drawing.Color]::FromArgb(255, 239, 237, 240)
    $titleColor = [System.Drawing.Color]::FromArgb(255, 24, 28, 35)
    $subColor = [System.Drawing.Color]::FromArgb(255, 65, 71, 85)
    $accent = [System.Drawing.Color]::FromArgb(255, 0, 122, 254)
    $glowAlpha = 30
  }

  $rect = New-Object System.Drawing.Rectangle(0, 0, $w, $h)
  $bg = New-Object System.Drawing.Drawing2D.LinearGradientBrush($rect, $bgTop, $bgBottom, 90)
  $g.FillRectangle($bg, $rect)

  # Soft brand-blue glow behind the mark.
  $glowPath = New-Object System.Drawing.Drawing2D.GraphicsPath
  $glowPath.AddEllipse(44, 54, 240, 240)
  $glow = New-Object System.Drawing.Drawing2D.PathGradientBrush($glowPath)
  $glow.CenterColor = [System.Drawing.Color]::FromArgb($glowAlpha, $accent.R, $accent.G, $accent.B)
  $glow.SurroundColors = @([System.Drawing.Color]::FromArgb(0, $accent.R, $accent.G, $accent.B))
  $g.FillPath($glow, $glowPath)

  # App icon (1024 px source, drawn at 128 px).
  $icon = [System.Drawing.Image]::FromFile($iconPath)
  $g.DrawImage($icon, (New-Object System.Drawing.Rectangle(100, 96, 128, 128)))
  $icon.Dispose()

  $title = New-Object System.Drawing.SolidBrush($titleColor)
  $sub = New-Object System.Drawing.SolidBrush($subColor)
  $accentBrush = New-Object System.Drawing.SolidBrush($accent)
  $titleFont = New-Object System.Drawing.Font(
    'Microsoft YaHei UI', 30,
    [System.Drawing.FontStyle]::Bold,
    [System.Drawing.GraphicsUnit]::Pixel
  )
  $subFont = New-Object System.Drawing.Font(
    'Microsoft YaHei UI', 15,
    [System.Drawing.FontStyle]::Regular,
    [System.Drawing.GraphicsUnit]::Pixel
  )
  $miniFont = New-Object System.Drawing.Font(
    'Segoe UI', 10,
    [System.Drawing.FontStyle]::Regular,
    [System.Drawing.GraphicsUnit]::Pixel
  )
  $center = New-Object System.Drawing.StringFormat
  $center.Alignment = [System.Drawing.StringAlignment]::Center

  $g.DrawString('谛听', $titleFont, $title,
    (New-Object System.Drawing.RectangleF(0, 262, $w, 48)), $center)
  $g.DrawString('本地 DNS 加速与守护', $subFont, $sub,
    (New-Object System.Drawing.RectangleF(0, 314, $w, 26)), $center)

  # DNS link motif echoing the brand mark.
  $pen = New-Object System.Drawing.Pen($accent, 2)
  $g.DrawLine($pen, 134, 392, 194, 392)
  $g.FillEllipse($accentBrush, 126, 388, 8, 8)
  $g.FillEllipse($accentBrush, 194, 388, 8, 8)

  $g.DrawString('DITING DNS', $miniFont, $sub,
    (New-Object System.Drawing.RectangleF(0, 520, $w, 20)), $center)

  $bmp.Save($OutPath, [System.Drawing.Imaging.ImageFormat]::Png)

  $pen.Dispose()
  $accentBrush.Dispose()
  $sub.Dispose()
  $title.Dispose()
  $miniFont.Dispose()
  $subFont.Dispose()
  $titleFont.Dispose()
  $center.Dispose()
  $glow.Dispose()
  $glowPath.Dispose()
  $bg.Dispose()
  $g.Dispose()
  $bmp.Dispose()

  Write-Output "[DITING] $OutPath"
}

function New-SmallImage {
  param([Parameter(Mandatory=$true)][string]$OutPath)

  $size = 128
  $bmp = New-Object System.Drawing.Bitmap($size, $size)
  $g = [System.Drawing.Graphics]::FromImage($bmp)
  $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
  $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
  $g.Clear([System.Drawing.Color]::Transparent)
  $icon = [System.Drawing.Image]::FromFile($iconPath)
  $g.DrawImage($icon, 0, 0, $size, $size)
  $icon.Dispose()
  $bmp.Save($OutPath, [System.Drawing.Imaging.ImageFormat]::Png)
  $g.Dispose()
  $bmp.Dispose()
  Write-Output "[DITING] $OutPath"
}

New-WizardPanel -Dark $true  -OutPath (Join-Path $outDir 'wizard.png')
New-WizardPanel -Dark $false -OutPath (Join-Path $outDir 'wizard-light.png')
New-SmallImage -OutPath (Join-Path $outDir 'wizard-small.png')
