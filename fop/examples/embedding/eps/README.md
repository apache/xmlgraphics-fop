# Render a trusted EPS graphic in PDF output

FOP can pass EPS through to PostScript output. For PDF, an embedding
application can register an XML Graphics Commons image converter on its
own FOP factory. This example converts RAW_EPS to an SVG DOM with
[JavaPostScript](https://github.com/carstenartur/JavaPostScript).
FOP uses Batik to paint the paths at the size specified in the FO document.
The converter has no service registration and is outside the regular
examples build. Other factories need no interpreter.

## Option A — use the stock FOP command line

For trusted documents, an external converter can also be discovered through
the XML Graphics Commons service provider interface. This is an alternative
to the per-factory example below. The third-party
[JavaPostScript FOP plugin](https://github.com/carstenartur/JavaPostScript/releases/tag/fop-0.1.0-alpha.4)
bundles the interpreter and registers an ImageConverter under META-INF/services.
It is not part of the Apache FOP distribution.

Use JDK 25 and the Apache FOP 2.12 binary distribution. Verify the plugin
JAR against the release checksum. From this example directory, run the
Unix launcher in a dedicated process with the plugin on its class path:

```sh
export JAVA_HOME=/path/to/jdk-25
FOP=/path/to/fop-2.12/fop
PLUGIN=/path/to/java-postscript-fop-0.1.0-alpha.4.jar
CLASSPATH="$PLUGIN" "$FOP/fop" -fo example.fo -pdf example.pdf
```

This leaves the distribution unchanged. Check the log for image errors and
run the PDF checks below. A successful exit alone does not guarantee that
the graphic was included. As a negative control, run the same command with
an empty CLASSPATH and a different output filename. With a stock distribution
the log should report a missing converter and the paths should be absent.

The plugin is visible to all factories in the same class loader. Keep it
off shared class paths that process untrusted files. Use only one method
at a time. The standalone interpreter JAR is unnecessary for option A.

## Option B — register a converter on one factory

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

## Check the PDF from either option

Open example.pdf. A yellow circle should be centered on a blue rectangle
with a half-inch white margin on each side. The EPS bounding box starts
at (10, 20), so ignoring its origin would shift or crop the graphic.
The optional check below uses Python 3 and PyMuPDF. It examines the PDF
paths and paints the page at 72 dpi to verify placement and color.
A blank page or a bitmap of the entire EPS must fail.

```sh
python3 - <<'PY'
import pymupdf

pdf = pymupdf.open("example.pdf")
assert len(pdf) == 1
page = pdf[0]
assert not page.get_image_info()
paths = page.get_drawings()
assert len(paths) == 2
assert paths[0]["rect"] == (36, 36, 180, 108)
assert paths[1]["rect"] == (84, 48, 132, 96)
assert any(item[0] == "c" for item in paths[1]["items"])
pixels = page.get_pixmap()
assert (pixels.width, pixels.height) == (216, 144)
# Allow small color management rounding differences.
for point, expected in [((30, 72), (255, 255, 255)), ((40, 40), (0, 0, 255)),
                        ((108, 72), (255, 255, 0))]:
    assert max(abs(a - b) for a, b in zip(pixels.pixel(*point), expected)) <= 2
PY
```

For option B, omit the registerConverter call and run the example
again with a clean output directory containing the two input files.
The error listener should report a missing converter and stop the run.

## Scope

Use only trusted FO and EPS files. PostScript is executable. The example
limits EPS input to 1,000,000 bytes and execution to 1,000,000 steps.
These limits do not isolate untrusted jobs or bound SVG and PDF memory.
The interpreter supports a subset of PostScript. Text can become outlines,
shadings can become images and embedded bitmaps retain their source
resolution. The sample targets RGB output, not production color separations.
