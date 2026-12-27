# Render a trusted EPS graphic in PDF output

FOP can pass EPS through to PostScript output. For PDF, an embedding
application can register an XML Graphics Commons image converter on its
own FOP factory. This example converts RAW_EPS to RENDERED_IMAGE with
[JavaPostScript](https://github.com/carstenartur/JavaPostScript).
The converter has no service registration and is outside the regular
examples build. Other factories need no interpreter.

## Run the example

Use JDK 25 for this optional example. Extract the
[Apache FOP 2.12 binary distribution](https://archive.apache.org/dist/xmlgraphics/fop/binaries/fop-2.12-bin.tar.gz)
and the [JavaPostScript 0.1.0-alpha.4 release ZIP](https://github.com/carstenartur/JavaPostScript/releases/tag/v0.1.0-alpha.4)
outside the checkout. Verify both releases, including SHA256SUMS in the
extracted ZIP. From this directory, set FOP to the directory containing
build and lib, and JPS to the directory containing the standalone JAR.

```sh
FOP=/path/to/fop-2.12/fop
JPS=/path/to/extracted-zip
java -cp "$FOP/build/*:$FOP/lib/*:$JPS/java-postscript-0.1.0-alpha.4.jar" ExampleEPS2PDF.java
```

On Windows use semicolons between class path entries. No Maven installation
or changes to the FOP distribution are required.

Open example.pdf. A yellow circle should be centered on a blue rectangle
with a half-inch white margin on each side. The EPS bounding box starts
at (10, 20), so ignoring its origin would shift or crop the graphic.
To check the PDF independently with Poppler and Python 3 with Pillow:

```sh
pdfimages -list example.pdf
pdftoppm -r 72 -singlefile -png example.pdf check
python3 - <<'PY'
from PIL import Image
page = Image.open("check.png").convert("RGB")
assert page.size == (216, 144)
for point in [(30, 72), (186, 72), (108, 30), (108, 114)]:
    assert page.getpixel(point) == (255, 255, 255)
for point in [(40, 40), (176, 104), (81, 72), (135, 72)]:
    assert page.getpixel(point) == (0, 0, 255)
for point in [(108, 72), (87, 72), (129, 72)]:
    assert page.getpixel(point) == (255, 255, 0)
PY
```

Expect one 288 by 144 pixel image at 144 dpi plus its soft mask.
As a negative control, omit the registerConverter call and run the example
again with a clean output directory containing the two input files.
The error listener should report a missing converter and stop the run.

## Scope

Use only trusted FO and EPS files. PostScript is executable. The example
limits EPS input to 1,000,000 bytes, interpreter steps to 1,000,000 and
output to 10,000,000 pixels. These limits do not isolate untrusted jobs.
The sample uses a subset of PostScript and rasterizes at a fixed resolution
before layout scaling. Enlarging the image reduces its effective resolution.
Text and paths inside the graphic become pixels.
