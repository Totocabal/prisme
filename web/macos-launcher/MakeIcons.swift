import AppKit
import CoreGraphics

let arguments = CommandLine.arguments
let artwork = URL(fileURLWithPath: arguments[1])
let output = URL(fileURLWithPath: arguments[2], isDirectory: true)
let iconSet = URL(fileURLWithPath: arguments[3], isDirectory: true)
let files = FileManager.default
try files.createDirectory(at: iconSet, withIntermediateDirectories: true)

guard let logo = NSImage(contentsOf: artwork) else { fatalError("Logo Prisme illisible") }
for side in [16, 32, 128, 256, 512] {
    for scale in [1, 2] {
        let pixels = side * scale
        guard let bitmap = NSBitmapImageRep(
            bitmapDataPlanes: nil, pixelsWide: pixels, pixelsHigh: pixels, bitsPerSample: 8,
            samplesPerPixel: 4, hasAlpha: true, isPlanar: false, colorSpaceName: .deviceRGB,
            bytesPerRow: 0, bitsPerPixel: 0
        ), let context = NSGraphicsContext(bitmapImageRep: bitmap) else { fatalError("Création d’image impossible") }
        NSGraphicsContext.saveGraphicsState()
        NSGraphicsContext.current = context
        let size = CGFloat(pixels)
        let plate = NSRect(x: size * 0.1, y: size * 0.1, width: size * 0.8, height: size * 0.8)
        NSColor(srgbRed: 0.09, green: 0.11, blue: 0.17, alpha: 1).setFill()
        NSBezierPath(roundedRect: plate, xRadius: size * 0.19, yRadius: size * 0.19).fill()
        logo.draw(in: NSRect(x: size * 0.25, y: size * 0.25, width: size * 0.5, height: size * 0.5))
        NSGraphicsContext.restoreGraphicsState()
        let suffix = scale == 2 ? "@2x" : ""
        try bitmap.representation(using: .png, properties: [:])!.write(
            to: iconSet.appendingPathComponent("icon_\(side)x\(side)\(suffix).png")
        )
    }
}

guard let mark = NSImage(contentsOf: URL(fileURLWithPath: arguments[4])) else {
    fatalError("Pictogramme de menu illisible")
}
var bounds = CGRect(x: 0, y: 0, width: 48, height: 48)
guard let context = CGContext(output.appendingPathComponent("MenuMark.pdf") as CFURL, mediaBox: &bounds, nil),
      let image = mark.cgImage(forProposedRect: &bounds, context: nil, hints: nil) else {
    fatalError("Création du pictogramme de menu impossible")
}
context.beginPDFPage(nil)
context.draw(image, in: bounds)
context.endPDFPage()
context.closePDF()
