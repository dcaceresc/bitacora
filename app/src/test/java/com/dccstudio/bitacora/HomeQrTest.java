package com.dccstudio.bitacora;

import com.google.zxing.common.BitMatrix;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class HomeQrTest {
    @Test public void cameraReadsInvitationInAllOrientations() throws Exception {
        JSONObject home=House.create("Casa","Dueño");
        String id=home.getString("homeId"), access=home.getString("access");
        BitMatrix matrix=new HomeQr(id,access).encode(220);
        for (int orientation=0;orientation<4;orientation++) {
            int w=matrix.getWidth();
            byte[] pixels=new byte[w*w];
            for (int y=0;y<w;y++) for (int x=0;x<w;x++)
                pixels[y*w+x]=(byte)(matrix.get(x,y)?0:255);
            HomeQr result=HomeQr.decode(pixels,w,w);
            assertTrue(id.equals(result.id));
            assertTrue(access.equals(result.access));
            matrix.rotate90();
        }
    }

    @Test public void rejectUnrelatedQrAndInvalidCredentials() {
        assertThrows(IllegalArgumentException.class,()->HomeQr.parse("https://example.org"));
        assertThrows(IllegalArgumentException.class,()->HomeQr.parse("BITACORA:2:ABCDEFGH:ABCDEFGHABCDEFGH"));
        assertThrows(IllegalArgumentException.class,()->HomeQr.parse("BITACORA:1:ABCDEFGH:123"));
        assertThrows(IllegalArgumentException.class,()->HomeQr.parse("BITACORA:1:ABCDEFGH:ABCDEFGHABCDEFGH:extra"));
    }
}
