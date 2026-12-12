package io.boxagent;

import java.security.GeneralSecurityException;
import org.junit.Test;
import static org.junit.Assert.*;
import com.google.zxing.*;
import com.google.zxing.qrcode.*;
import com.google.zxing.common.*;

public class LinkCipherTest {
    @Test public void qrAndFrameRoundTrip() throws Exception {
        String original=LinkCipher.create();
        BitMatrix matrix=new QRCodeWriter().encode(original,BarcodeFormat.QR_CODE,360,360);
        byte[] pixels=new byte[360*360];
        for(int y=0;y<360;y++)for(int x=0;x<360;x++)pixels[y*360+x]=matrix.get(x,y)?0:(byte)255;
        LuminanceSource source=new PlanarYUVLuminanceSource(pixels,360,360,0,0,360,360,false);
        String scanned=new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(source))).getText();
        LinkCipher tv=new LinkCipher(original),phone=new LinkCipher(scanned);
        assertEquals(tv.topic,phone.topic);
        byte[] frame=new byte[400000];
        new java.util.Random(4).nextBytes(frame);
        assertArrayEquals(frame,phone.open("response",tv.seal("response",frame),100));
    }
    @Test public void rejectsReplayWrongChannelAndTampering() throws Exception {
        LinkCipher link=new LinkCipher(LinkCipher.create());
        byte[] packet=link.seal("request",new byte[]{3});
        assertThrows(GeneralSecurityException.class,()->link.open("reply",packet,0));
        link.open("request",packet,0);
        assertThrows(GeneralSecurityException.class,()->link.open("request",packet,1));
        packet[13]^=1;
        assertThrows(GeneralSecurityException.class,()->link.open("request",packet,2));
    }
    @Test public void invalidCodesAndKeys() throws Exception {
        assertThrows(IllegalArgumentException.class,()->new LinkCipher("https://example.com"));
        LinkCipher a=new LinkCipher(LinkCipher.create()),b=new LinkCipher(LinkCipher.create());
        assertThrows(GeneralSecurityException.class,()->b.open("request",a.seal("request",new byte[2]),0));
    }
}
