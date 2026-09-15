Add-Type -AssemblyName System.Drawing
$img = [System.Drawing.Image]::FromFile("icon.png")
$bitmap = new-object System.Drawing.Bitmap $img
$img.Dispose()
$bitmap.MakeTransparent([System.Drawing.Color]::White)
$bitmap.Save("icon_transparent.png", [System.Drawing.Imaging.ImageFormat]::Png)
$bitmap.Dispose()
