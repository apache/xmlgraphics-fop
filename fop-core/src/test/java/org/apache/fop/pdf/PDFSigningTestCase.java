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

/* $Id$ */
package org.apache.fop.pdf;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Date;
import java.util.StringTokenizer;

import javax.xml.transform.Result;
import javax.xml.transform.Source;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.sax.SAXResult;
import javax.xml.transform.stream.StreamSource;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x9.X9ObjectIdentifiers;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.SignerInformation;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.util.encoders.Hex;
import org.junit.Assert;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import org.apache.fop.apps.FOUserAgent;
import org.apache.fop.apps.Fop;
import org.apache.fop.apps.FopFactory;
import org.apache.fop.apps.MimeConstants;
import org.apache.fop.fo.pagination.LayoutMasterSetTestCase;

public class PDFSigningTestCase {
    private static final long ONE_DAY_MILLIS = 86400000L;
    private static final int EC_KEY_SIZE = 256;

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void testFO() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        foToOutput(out, false, getRSAKeystore(), null);
        String endStr = checkOutput(out);
        Assert.assertTrue(endStr.contains("/FT /Sig\n"
                + "  /Type /Annot\n"
                + "  /Subtype /Widget\n"
                + "  /F 132\n"
                + "  /T (Signature1)\n"
                + "  /TU (Signature1)\n"
                + "  /Rect [0 0 0 0]"));
        Assert.assertFalse(out.toString().contains("/DigestMethod"));
    }

    @Test
    public void testWithObjectStreams() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        foToOutput(out, true, getRSAKeystore(), null);
        String endStr = checkOutput(out);
        Assert.assertFalse(endStr.contains("/Subtype /Widget"));
    }

    @Test
    public void testECSignature() throws Exception {
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("EC");
        keyGen.initialize(EC_KEY_SIZE);
        KeyPair keyPair = keyGen.generateKeyPair();
        X500Name subject = new X500Name("CN=FOP EC Test");
        long now = System.currentTimeMillis();
        X509Certificate cert = new JcaX509CertificateConverter().getCertificate(
                new JcaX509v3CertificateBuilder(subject, BigInteger.ONE, new Date(now - ONE_DAY_MILLIS),
                        new Date(now + ONE_DAY_MILLIS), subject, keyPair.getPublic())
                        .build(new JcaContentSignerBuilder("SHA256withECDSA").build(keyPair.getPrivate())));
        char[] password = "test".toCharArray();
        KeyStore keystore = KeyStore.getInstance("PKCS12");
        keystore.load(null, null);
        keystore.setKeyEntry("ec", keyPair.getPrivate(), password, new Certificate[] {cert});
        File keystoreFile = temporaryFolder.newFile("fop-ec-sign.pkcs12");
        try (OutputStream keystoreOut = new FileOutputStream(keystoreFile)) {
            keystore.store(keystoreOut, password);
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        foToOutput(out, false, keystoreFile.toURI().toString(), "test");
        checkOutput(out);

        byte[] pdf = out.toByteArray();
        StringTokenizer byteRange = new StringTokenizer(out.toString().split("/ByteRange ")[1]);
        byteRange.nextToken();
        int startOfContents = Integer.parseInt(byteRange.nextToken());
        int endOfContents = Integer.parseInt(byteRange.nextToken());
        int sizeOfEnd = Integer.parseInt(byteRange.nextToken().replace("]", ""));
        byte[] signedContent = new byte[startOfContents + sizeOfEnd];
        System.arraycopy(pdf, 0, signedContent, 0, startOfContents);
        System.arraycopy(pdf, endOfContents, signedContent, startOfContents, sizeOfEnd);
        byte[] contents = Hex.decode(new String(pdf, startOfContents + 1, endOfContents - startOfContents - 2,
                StandardCharsets.US_ASCII));

        CMSSignedData signedData = new CMSSignedData(new CMSProcessableByteArray(signedContent),
                new ByteArrayInputStream(contents));
        SignerInformation signer = signedData.getSignerInfos().getSigners().iterator().next();
        Assert.assertEquals(X9ObjectIdentifiers.ecdsa_with_SHA256.getId(), signer.getEncryptionAlgOID());
        Assert.assertTrue(signer.verify(new JcaSimpleSignerInfoVerifierBuilder().build(cert)));
    }

    private String getRSAKeystore() {
        return PDFSigningTestCase.class.getResource("keystore.pkcs12").toString();
    }

    private String checkOutput(ByteArrayOutputStream out) throws Exception {
        StringTokenizer byteRange = new StringTokenizer(out.toString().split("/ByteRange ")[1]);
        byteRange.nextToken();
        int startOfContents = Integer.parseInt(byteRange.nextToken());
        int endOfContents = Integer.parseInt(byteRange.nextToken());
        int sizeOfEnd = Integer.parseInt(byteRange.nextToken().replace("]", ""));
        int sizeOfContents = 18944;
        Assert.assertEquals(endOfContents, startOfContents + sizeOfContents + 2);
        Assert.assertEquals(out.size(), startOfContents + sizeOfContents + 2 + sizeOfEnd);
        ByteArrayInputStream bis = new ByteArrayInputStream(out.toByteArray());
        bis.skip(startOfContents);
        Assert.assertEquals(bis.read(), '<');
        bis.skip(sizeOfContents);
        Assert.assertEquals(bis.read(), '>');
        byte[] end = new byte[200];
        bis.read(end);
        String endStr = new String(end);
        Assert.assertTrue(endStr.contains(
                "/ByteRange [0 " + startOfContents + " " + endOfContents + " " + sizeOfEnd + "]"));
        return endStr;
    }

    private void foToOutput(ByteArrayOutputStream out, boolean objectStreams, String keystore,
                            String password) throws Exception {
        FopFactory fopFactory = getFopFactory(objectStreams, keystore, password);
        FOUserAgent userAgent = fopFactory.newFOUserAgent();
        Fop fop = fopFactory.newFop(MimeConstants.MIME_PDF, userAgent, out);
        Transformer transformer = TransformerFactory.newInstance().newTransformer();
        Source src = new StreamSource(LayoutMasterSetTestCase.class.getResourceAsStream("side-regions.fo"));
        Result res = new SAXResult(fop.getDefaultHandler());
        transformer.transform(src, res);
    }

    private FopFactory getFopFactory(boolean objectStreams, String pkcs, String password) throws Exception {
        String fopxconf = "<fop version=\"1.0\">\n"
                + "  <renderers>\n"
                + "    <renderer mime=\"application/pdf\">\n";
        if (objectStreams) {
            fopxconf += "<use-object-streams>true</use-object-streams>";
        }
        fopxconf += "    <sign-params>\n"
                + "      <keystore>" + pkcs + "</keystore>\n"
                + (password == null ? "" : "      <password>" + password + "</password>\n")
                + "    </sign-params>\n"
                + "    </renderer>\n"
                + "  </renderers>\n"
                + "</fop>\n";
        return FopFactory.newInstance(new File(".").toURI(),
                new ByteArrayInputStream(fopxconf.getBytes()));
    }
}
