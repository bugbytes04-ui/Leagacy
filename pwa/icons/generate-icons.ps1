Add-Type -AssemblyName System.Drawing

$Espresso = [System.Drawing.Color]::FromArgb(255, 44, 34, 30)      # #2C221E
$Terracotta = [System.Drawing.Color]::FromArgb(255, 184, 93, 59)   # #B85D3B
$Linen = [System.Drawing.Color]::FromArgb(255, 250, 247, 242)      # #FAF7F2

function New-Icon {
    param(
        [int]$Size,
        [string]$Path,
        [double]$RingScale = 0.72,   # terracotta ring diameter as fraction of canvas
        [double]$LetterScale = 0.46, # letter height as fraction of canvas
        [int]$Padding = 0            # extra inset for maskable icons
    )

    $bmp = New-Object System.Drawing.Bitmap($Size, $Size)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    $g.TextRenderingHint = [System.Drawing.Text.TextRenderingHint]::AntiAliasGridFit

    # Espresso background (fully opaque - iOS strips alpha)
    $bg = New-Object System.Drawing.SolidBrush($Espresso)
    $g.FillRectangle($bg, 0, 0, $Size, $Size)

    $inner = $Size - (2 * $Padding)
    $cx = $Size / 2.0
    $cy = $Size / 2.0

    # Terracotta ring
    $ringD = $inner * $RingScale
    $pen = New-Object System.Drawing.Pen($Terracotta, [Math]::Max(2.0, $Size * 0.028))
    $g.DrawEllipse($pen, $cx - $ringD / 2, $cy - $ringD / 2, $ringD, $ringD)

    # Serif "L" centered in the ring
    $fontSize = [Math]::Max(8.0, $Size * $LetterScale)
    $font = New-Object System.Drawing.Font("Georgia", $fontSize, [System.Drawing.FontStyle]::Bold, [System.Drawing.GraphicsUnit]::Pixel)
    $sf = New-Object System.Drawing.StringFormat
    $sf.Alignment = [System.Drawing.StringAlignment]::Center
    $sf.LineAlignment = [System.Drawing.StringAlignment]::Center
    $textRect = [System.Drawing.RectangleF]::new(0.0, [float]($Size * 0.01), [float]$Size, [float]$Size)
    $fg = New-Object System.Drawing.SolidBrush($Linen)
    $g.DrawString("L", $font, $fg, $textRect, $sf)

    $fg.Dispose(); $font.Dispose(); $pen.Dispose(); $bg.Dispose(); $g.Dispose()

    $bmp.Save($Path, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
    Write-Host "wrote $Path ($Size x $Size)"
}

$dir = Split-Path -Parent $MyInvocation.MyCommand.Path
New-Icon -Size 180 -Path (Join-Path $dir "apple-touch-icon.png")
New-Icon -Size 192 -Path (Join-Path $dir "icon-192.png")
New-Icon -Size 512 -Path (Join-Path $dir "icon-512.png")
# Maskable: art inside the 80% safe zone (more padding, smaller ring)
New-Icon -Size 512 -Path (Join-Path $dir "icon-maskable-512.png") -RingScale 0.58 -LetterScale 0.34 -Padding 51
