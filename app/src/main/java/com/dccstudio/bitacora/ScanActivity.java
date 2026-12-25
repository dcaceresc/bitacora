package com.dccstudio.bitacora;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.hardware.Camera;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import com.google.zxing.ReaderException;
import java.io.IOException;
import java.util.concurrent.*;

@SuppressWarnings("deprecation")
public final class ScanActivity extends Activity implements SurfaceHolder.Callback {
    private final ExecutorService decoder=Executors.newSingleThreadExecutor();
    private Camera camera;
    private SurfaceView preview;
    private TextView hint;
    private boolean resumed,ready;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setBackgroundColor(Color.BLACK);
        hint=new TextView(this);
        hint.setText("Apunta al QR de Invitar / Unirse");
        hint.setTextSize(18);
        hint.setTextColor(Color.WHITE);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(24,80,24,24);
        body.addView(hint);
        FrameLayout area=new FrameLayout(this);
        body.addView(area,new LinearLayout.LayoutParams(-1,0,1));
        preview=new SurfaceView(this);
        area.addView(preview,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        preview.getHolder().addCallback(this);
        Button cancel=new Button(this);
        cancel.setText("Ingresar datos manualmente");
        cancel.setOnClickListener(v -> finish());
        body.addView(cancel);
        body.setPadding(0,0,0,80);
        setContentView(body);
        if (checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.CAMERA},1);
    }

    @Override public void onRequestPermissionsResult(int request,String[] names,int[] grants) {
        super.onRequestPermissionsResult(request,names,grants);
        if (grants.length==0 || grants[0]!=PackageManager.PERMISSION_GRANTED) unavailable();
        else start();
    }

    @Override protected void onResume() { super.onResume(); resumed=true; start(); }
    @Override protected void onPause() { resumed=false; stop(); super.onPause(); }
    @Override protected void onDestroy() { decoder.shutdownNow(); super.onDestroy(); }
    @Override public void surfaceCreated(SurfaceHolder holder) { ready=true; start(); }
    @Override public void surfaceChanged(SurfaceHolder holder,int format,int w,int h) {}
    @Override public void surfaceDestroyed(SurfaceHolder holder) { ready=false; stop(); }

    private void unavailable() {
        Toast.makeText(this,"Cámara no disponible. Ingresa el ID y el código manualmente.",Toast.LENGTH_LONG).show();
        finish();
    }

    private void stop() {
        if (camera==null) return;
        Camera current=camera;
        camera=null;
        current.release();
    }

    private void start() {
        if (!ready || !resumed || camera!=null || isFinishing() ||
                checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED) return;
        try {
            Camera.CameraInfo info=new Camera.CameraInfo();
            int index=0;
            for (;index<Camera.getNumberOfCameras();index++) {
                Camera.getCameraInfo(index,info);
                if (info.facing==Camera.CameraInfo.CAMERA_FACING_BACK) break;
            }
            if (index==Camera.getNumberOfCameras()) { unavailable(); return; }
            camera=Camera.open(index);
            int rotation=(info.orientation-getWindowManager().getDefaultDisplay().getRotation()*90+360)%360;
            camera.setDisplayOrientation(rotation);
            Camera.Parameters params=camera.getParameters();
            if (params.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))
                params.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            camera.setParameters(params);
            Camera.Size size=params.getPreviewSize();
            int w=rotation%180==0?size.width:size.height;
            int h=rotation%180==0?size.height:size.width;
            View area=(View)preview.getParent();
            float scale=Math.min(area.getWidth()/(float)w,area.getHeight()/(float)h);
            preview.setLayoutParams(new FrameLayout.LayoutParams(Math.round(w*scale),Math.round(h*scale),Gravity.CENTER));
            camera.setPreviewDisplay(preview.getHolder());
            camera.startPreview();
            readFrame(camera,size);
        } catch (IOException | RuntimeException e) { stop(); unavailable(); }
    }

    private void readFrame(Camera current,Camera.Size size) {
        if (current!=camera || isFinishing()) return;
        current.setOneShotPreviewCallback((bytes,source) -> {
            if (source!=camera || bytes==null) return;
            decoder.execute(() -> {
                try {
                    HomeQr qr=HomeQr.decode(bytes,size.width,size.height);
                    runOnUiThread(() -> {
                        if (source!=camera) return;
                        setResult(RESULT_OK,new Intent().putExtra("id",qr.id).putExtra("access",qr.access));
                        finish();
                    });
                } catch (ReaderException | IllegalArgumentException e) {
                    runOnUiThread(() -> {
                        if (source!=camera) return;
                        if (e instanceof IllegalArgumentException) hint.setText("Busca el QR de Bitácora del dueño.");
                        preview.postDelayed(() -> readFrame(source,size),150);
                    });
                }
            });
        });
    }
}
