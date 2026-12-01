package com.ceos24.autedi.support;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;

/** 외부 사진이나 API 없이 JPEG EXIF·PNG eXIf를 포함하는 작은 고정 이미지를 만든다. */
public final class TestWorksheetImages {
    private TestWorksheetImages() {}

    public static BufferedImage pattern(int width, int height, boolean alpha) {
        BufferedImage image =
                new BufferedImage(width, height, alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int opacity = alpha ? (80 + 20 * (x + y)) % 256 : 255;
                image.setRGB(
                        x, y, opacity << 24 | ((40 + x * 37) % 256) << 16 | ((30 + y * 51) % 256) << 8 | (15 + x + y));
            }
        }
        return image;
    }

    public static byte[] png(int width, int height) throws IOException {
        return encode(pattern(width, height, true), "png");
    }

    public static byte[] withOrientation(boolean jpeg, int orientation, ByteOrder order) throws IOException {
        return withOrientationEntry(jpeg, 3, orientation, order);
    }

    /**
     * EXIF 방향 태그를 지정한 TIFF 타입(1 BYTE, 3 SHORT, 4 LONG, 그 밖의 값은 그대로)으로 기록한다. 삼성 스크린샷은 LONG 타입에 값 0을
     * 쓴다.
     */
    public static byte[] withOrientationEntry(boolean jpeg, int tagType, int value, ByteOrder order)
            throws IOException {
        byte[] source = encode(pattern(2, 3, !jpeg), jpeg ? "jpeg" : "png");
        ByteBuffer tiff = ByteBuffer.allocate(26).order(order);
        tiff.put((byte) (order == ByteOrder.LITTLE_ENDIAN ? 'I' : 'M'));
        tiff.put(tiff.get(0));
        tiff.putShort((short) 42).putInt(8).putShort((short) 1);
        tiff.putShort((short) 274).putShort((short) tagType).putInt(1);
        switch (tagType) {
            case 1 -> tiff.put((byte) value).put(new byte[3]);
            case 4 -> tiff.putInt(value);
            default -> tiff.putShort((short) value).putShort((short) 0);
        }
        tiff.putInt(0);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (jpeg) {
            out.write(source, 0, 2);
            out.write(new byte[] {(byte) 255, (byte) 225, 0, 34, 'E', 'x', 'i', 'f', 0, 0});
            out.write(tiff.array());
            out.write(source, 2, source.length - 2);
        } else {
            out.write(source, 0, 33);
            byte[] type = "eXIf".getBytes(StandardCharsets.US_ASCII);
            out.write(ByteBuffer.allocate(4).putInt(tiff.capacity()).array());
            out.write(type);
            out.write(tiff.array());
            CRC32 crc = new CRC32();
            crc.update(type);
            crc.update(tiff.array());
            out.write(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
            out.write(source, 33, source.length - 33);
        }
        return out.toByteArray();
    }

    public static byte[] oversizedHeader() throws IOException {
        byte[] png = png(2, 3);
        ByteBuffer.wrap(png).putInt(16, 8000).putInt(20, 6000);
        CRC32 crc = new CRC32();
        crc.update(Arrays.copyOfRange(png, 12, 29));
        ByteBuffer.wrap(png).putInt(29, (int) crc.getValue());
        return png;
    }

    public static byte[] hdrJpeg(boolean adobe) throws IOException {
        String adobeXmp =
                xmp("xmlns:g='http://ns.adobe.com/hdr-gain-map/1.0/' g:Version='1.0' g:BaseRenditionIsHDR='False'", "");
        String appleXmp = xmp(
                "xmlns:p='http://ns.apple.com/pixeldatainfo/1.0/'",
                "<p:AuxiliaryImageType>urn:com:apple:photo:2020:aux:hdrgainmap</p:AuxiliaryImageType>");
        return jpegWithAuxiliary(adobe ? adobeXmp : null, adobe ? adobeXmp : appleXmp);
    }

    /** 실제 MPF 인덱스와 별도 XMP를 가진 두 JPEG. 기본 사진은 2×3·EXIF 6, 보조 이미지는 1×1이다. */
    public static byte[] jpegWithAuxiliary(String primaryXmp, String auxiliaryXmp) throws IOException {
        return jpegWithAuxiliary(primaryXmp, auxiliaryXmp, false);
    }

    /**
     * 갤럭시 Ultra HDR처럼 보조 이미지가 "APP1(XMP) 다음에 JFIF APP0"가 오는 구조. ImageIO는 이 보조 이미지의 메타데이터를 읽지
     * 못해 예외를 던진다.
     */
    public static byte[] hdrJpegWithJfifAfterXmpInAuxiliary() throws IOException {
        String adobeXmp =
                xmp("xmlns:g='http://ns.adobe.com/hdr-gain-map/1.0/' g:Version='1.0' g:BaseRenditionIsHDR='False'", "");
        return jpegWithAuxiliary(adobeXmp, adobeXmp, true);
    }

    /**
     * 갤럭시 Ultra HDR 스크린샷처럼 기본 이미지에 "APP1(EXIF)·APP1(XMP) 다음에 JFIF APP0"가 오는 구조. ImageIO는 기본 이미지
     * 메타데이터도 읽지 못해 예외를 던진다.
     */
    public static byte[] hdrJpegWithJfifAfterXmpInPrimary() throws IOException {
        String adobeXmp =
                xmp("xmlns:g='http://ns.adobe.com/hdr-gain-map/1.0/' g:Version='1.0' g:BaseRenditionIsHDR='False'", "");
        return jpegWithAuxiliary(adobeXmp, adobeXmp, true, true);
    }

    private static byte[] jpegWithAuxiliary(String primaryXmp, String auxiliaryXmp, boolean keepAuxiliaryJfif)
            throws IOException {
        return jpegWithAuxiliary(primaryXmp, auxiliaryXmp, keepAuxiliaryJfif, false);
    }

    private static byte[] jpegWithAuxiliary(
            String primaryXmp, String auxiliaryXmp, boolean keepAuxiliaryJfif, boolean keepPrimaryJfif)
            throws IOException {
        byte[] primaryExif = withOrientation(true, 6, ByteOrder.BIG_ENDIAN);
        byte[] primary = keepPrimaryJfif ? primaryExif : withoutJfif(primaryExif);
        if (primaryXmp != null) primary = withXmp(primary, primaryXmp);
        byte[] auxiliaryJpeg = encode(pattern(1, 1, false), "jpeg");
        byte[] auxiliary = keepAuxiliaryJfif ? auxiliaryJpeg : withoutJfif(auxiliaryJpeg);
        if (auxiliaryXmp != null) auxiliary = withXmp(auxiliary, auxiliaryXmp);
        int primaryLength = primary.length + 90;
        ByteBuffer mpf = ByteBuffer.allocate(86);
        mpf.put(new byte[] {'M', 'P', 'F', 0, 'M', 'M'})
                .putShort((short) 42)
                .putInt(8)
                .putShort((short) 3);
        mpf.putShort((short) 0xb000).putShort((short) 7).putInt(4).put(new byte[] {'0', '1', '0', '0'});
        mpf.putShort((short) 0xb001).putShort((short) 4).putInt(1).putInt(2);
        mpf.putShort((short) 0xb002).putShort((short) 7).putInt(32).putInt(50).putInt(0);
        mpf.putInt(0x030000).putInt(primaryLength).putInt(0).putInt(0);
        mpf.putInt(0).putInt(auxiliary.length).putInt(primaryLength - 10).putInt(0);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(withJpegSegment(primary, 0xe2, mpf.array()));
        out.write(auxiliary);
        return out.toByteArray();
    }

    public static String xmp(String attributes, String content) {
        return "<x:xmpmeta xmlns:x='adobe:ns:meta/'><r:RDF xmlns:r='http://www.w3.org/1999/02/22-rdf-syntax-ns#'>"
                + "<r:Description " + attributes + ">" + content + "</r:Description></r:RDF></x:xmpmeta>";
    }

    private static byte[] withXmp(byte[] jpeg, String xml) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write("http://ns.adobe.com/xap/1.0/\0".getBytes(StandardCharsets.US_ASCII));
        out.write(xml.getBytes(StandardCharsets.UTF_8));
        return withJpegSegment(jpeg, 0xe1, out.toByteArray());
    }

    private static byte[] withJpegSegment(byte[] jpeg, int marker, byte[] payload) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(jpeg, 0, 2);
        out.write(255);
        out.write(marker);
        out.write(ByteBuffer.allocate(2).putShort((short) (payload.length + 2)).array());
        out.write(payload);
        out.write(jpeg, 2, jpeg.length - 2);
        return out.toByteArray();
    }

    /** EXIF JPEG로 구성한다. JFIF APP0를 뒤로 밀면 ImageIO의 메타데이터 판독에서 거부된다. */
    private static byte[] withoutJfif(byte[] jpeg) throws IOException {
        int pos = 2;
        while ((jpeg[pos] & 255) == 255 && (jpeg[pos + 1] & 255) != 0xda) {
            int length = ((jpeg[pos + 2] & 255) << 8) | (jpeg[pos + 3] & 255);
            if ((jpeg[pos + 1] & 255) == 0xe0) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                out.write(jpeg, 0, pos);
                out.write(jpeg, pos + 2 + length, jpeg.length - pos - 2 - length);
                return out.toByteArray();
            }
            pos += 2 + length;
        }
        return jpeg;
    }

    private static byte[] encode(BufferedImage image, String format) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (!ImageIO.write(image, format, out)) throw new IOException("테스트 이미지 인코더가 없습니다.");
        return out.toByteArray();
    }
}
