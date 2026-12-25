package com.dccstudio.bitacora;

import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.util.Collections;

final class HomeQr {
    final String id,access;

    HomeQr(String id,String access) {
        this.id=HomeAccess.normalize(id,8);
        this.access=HomeAccess.normalize(access,16);
    }

    BitMatrix encode(int size) throws WriterException {
        return new QRCodeWriter().encode("BITACORA:1:"+id+":"+access,BarcodeFormat.QR_CODE,size,size,
                Collections.singletonMap(EncodeHintType.ERROR_CORRECTION,ErrorCorrectionLevel.M));
    }

    static HomeQr parse(String text) {
        String[] parts=text.split(":",-1);
        if (parts.length!=4 || !"BITACORA".equals(parts[0]) || !"1".equals(parts[1]))
            throw new IllegalArgumentException("Este QR no es una invitación de Bitácora.");
        return new HomeQr(parts[2],parts[3]);
    }

    static HomeQr decode(byte[] frame,int width,int height) throws ReaderException {
        LuminanceSource source=new PlanarYUVLuminanceSource(frame,width,height,0,0,width,height,false);
        return parse(new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(source))).getText());
    }
}
