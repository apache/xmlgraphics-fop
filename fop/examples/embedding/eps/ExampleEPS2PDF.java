/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import javax.xml.transform.TransformerFactory;
import javax.xml.transform.sax.SAXResult;
import javax.xml.transform.stream.StreamSource;

import org.w3c.dom.Element;

import org.apache.batik.anim.dom.SAXSVGDocumentFactory;
import org.apache.batik.util.XMLResourceDescriptor;
import org.apache.fop.apps.FopFactory;
import org.apache.fop.apps.MimeConstants;
import org.apache.fop.events.EventFormatter;
import org.apache.fop.events.model.EventSeverity;
import org.apache.fop.image.loader.batik.BatikImageFlavors;
import org.apache.xmlgraphics.image.loader.Image;
import org.apache.xmlgraphics.image.loader.ImageException;
import org.apache.xmlgraphics.image.loader.ImageFlavor;
import org.apache.xmlgraphics.image.loader.impl.AbstractImageConverter;
import org.apache.xmlgraphics.image.loader.impl.ImageRawStream;
import org.apache.xmlgraphics.image.loader.impl.ImageXMLDOM;

import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.eps.EpsReader;
import io.github.carstenartur.postscript.render.Java2DFontMetrics;
import io.github.carstenartur.postscript.render.SvgRenderer;

/** Opt in to converting trusted EPS graphics for one FOP factory. */
public final class ExampleEPS2PDF extends AbstractImageConverter {
    private static final int MAX_BYTES = 1_000_000;

    @Override
    public ImageFlavor getSourceFlavor() {
        return ImageFlavor.RAW_EPS;
    }

    @Override
    public ImageFlavor getTargetFlavor() {
        return BatikImageFlavors.SVG_DOM;
    }

    @Override
    public Image convert(Image source, Map<String, Object> hints) throws IOException, ImageException {
        checkSourceFlavor(source);
        try (InputStream in = ((ImageRawStream) source).createInputStream()) {
            byte[] data = in.readNBytes(MAX_BYTES + 1);
            if (data.length > MAX_BYTES) {
                throw new ImageException("EPS input exceeds " + MAX_BYTES + " bytes");
            }
            Interpreter interpreter = new Interpreter(1_000_000, new Java2DFontMetrics());
            var document = new EpsReader(interpreter, MAX_BYTES).readStreaming(data);
            var viewport = document.viewport();
            String svg = new SvgRenderer().render(document.interpret(interpreter), viewport);
            var parser = new SAXSVGDocumentFactory(XMLResourceDescriptor.getXMLParserClassName());
            var dom = parser.createSVGDocument(null, new StringReader(svg));
            // Give Batik the physical extent as well as the renderer's viewBox.
            dom.getDocumentElement().setAttribute("width", viewport.width() + "pt");
            dom.getDocumentElement().setAttribute("height", viewport.height() + "pt");
            // Batik expects SVG 1.1 image links and rendering hints.
            var images = dom.getElementsByTagNameNS(BatikImageFlavors.SVG_DOM.getNamespace(), "image");
            for (int i = 0; i < images.getLength(); i++) {
                Element image = (Element) images.item(i);
                image.setAttributeNS("http://www.w3.org/1999/xlink", "xlink:href",
                        image.getAttribute("href"));
                image.removeAttribute("href");
                if ("pixelated".equals(image.getAttribute("image-rendering"))) {
                    image.setAttribute("image-rendering", "optimizeSpeed");
                }
            }
            return new ImageXMLDOM(source.getInfo(), dom, BatikImageFlavors.SVG_DOM);
        } catch (RuntimeException e) {
            throw new ImageException("Cannot render EPS " + source.getInfo().getOriginalURI(), e);
        }
    }

    /** Run from the example directory with the supplied trusted files. */
    public static void main(String[] args) throws Exception {
        FopFactory factory = FopFactory.newInstance(Path.of(".").toUri());
        factory.getImageManager().getRegistry().registerConverter(new ExampleEPS2PDF());
        var agent = factory.newFOUserAgent();
        // Otherwise FOP can report a missing image and still produce a PDF.
        agent.getEventBroadcaster().addEventListener(event -> {
            if (event.getSeverity() == EventSeverity.ERROR || event.getSeverity() == EventSeverity.FATAL) {
                throw new IllegalStateException(EventFormatter.format(event));
            }
        });
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        var fop = factory.newFop(MimeConstants.MIME_PDF, agent, out);
        TransformerFactory.newInstance().newTransformer().transform(
                new StreamSource("example.fo"), new SAXResult(fop.getDefaultHandler()));
        Files.write(Path.of("example.pdf"), out.toByteArray());
    }
}
