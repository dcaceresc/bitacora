package com.dccstudio.bitacora;

import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.io.InputStream;
import java.util.Locale;

final class Navigation {
    private final MainActivity app;
    private String cachedUrl;
    private Bitmap photo;

    Navigation(MainActivity app) { this.app=app; }
    private int dp(int size) { return app.dp(size); }

    private void center(LinearLayout parent,String text,int size,int color) {
        app.label(parent,text,size,color).setGravity(Gravity.CENTER);
    }

    void welcome(LinearLayout page) {
        int height=app.getResources().getDisplayMetrics().heightPixels;
        page.setPadding(dp(28),Math.max(dp(38),height/6),dp(28),dp(32));
        ImageView logo=new ImageView(app);
        logo.setImageDrawable(new Icon(6,app.colors.accent));
        LinearLayout.LayoutParams mark=new LinearLayout.LayoutParams(dp(84),dp(84));
        mark.gravity=Gravity.CENTER_HORIZONTAL;
        page.addView(logo,mark);
        center(page,"Bitácora",42,app.colors.text);
        center(page,"Las tareas de tu hogar, en un solo lugar.",17,app.colors.muted);
        Space gap=new Space(app);
        page.addView(gap,new LinearLayout.LayoutParams(-1,dp(38)));
        if (GoogleLogin.ENABLED) {
            app.button(page,"Iniciar sesión con Google",true,() -> GoogleLogin.start(app));
            center(page,"Después te pediremos permiso para recuperar tu hogar desde Google Drive.",14,app.colors.muted);
        }
        app.button(page,"Cuentas sin conexión",false,app::localAccounts);
    }

    private ImageButton menu;

    void menuState(boolean open) {
        menu.setContentDescription(open ? "Cerrar menú de Bitácora" : "Abrir menú de Bitácora");
    }

    void header(LinearLayout bar) {
        bar.removeAllViews();
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(20),dp(6),dp(10),dp(4));
        TextView title=new TextView(app);
        title.setText("Bitácora");
        title.setTextColor(app.colors.accent);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextSize(22);
        bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        menu=new ImageButton(app);
        menu.setContentDescription("Abrir menú de Bitácora");
        menu.setImageDrawable(new Icon(7,app.colors.text));
        menu.setBackgroundColor(Color.TRANSPARENT);
        menu.setPadding(dp(11),dp(11),dp(11),dp(11));
        menu.setScaleType(ImageView.ScaleType.FIT_CENTER);
        menu.setOnClickListener(v -> app.toggleMenu());
        bar.addView(menu,dp(48),dp(48));
    }

    private void avatar(LinearLayout body,String name,String url) {
        FrameLayout frame=new FrameLayout(app);
        GradientDrawable circle=new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(app.colors.tint);
        frame.setBackground(circle);
        frame.setClipToOutline(true);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(88),dp(88));
        p.gravity=Gravity.CENTER_HORIZONTAL;
        p.topMargin=dp(2);
        p.bottomMargin=dp(8);
        body.addView(frame,p);
        TextView initials=new TextView(app);
        initials.setText(initials(name));
        initials.setGravity(Gravity.CENTER);
        initials.setTypeface(Typeface.DEFAULT_BOLD);
        initials.setTextColor(app.colors.accent);
        initials.setTextSize(28);
        frame.addView(initials,-1,-1);
        if (url.isEmpty()) return;
        ImageView image=new ImageView(app);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        frame.addView(image,-1,-1);
        if (url.equals(cachedUrl) && photo!=null) { image.setImageBitmap(photo); return; }
        new Thread(() -> {
            try {
                URL source=new URL(url);
                if (!"https".equals(source.getProtocol()) || !source.getHost().endsWith(".googleusercontent.com")) return;
                HttpsURLConnection conn=(HttpsURLConnection)source.openConnection();
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                try (InputStream in=conn.getInputStream()) {
                    Bitmap result=BitmapFactory.decodeStream(in);
                    app.runOnUiThread(() -> {
                        if (!app.isDestroyed() && result!=null && url.equals(Store.prefs(app).getString("photo",""))) {
                            cachedUrl=url;
                            photo=result;
                            image.setImageBitmap(result);
                        }
                    });
                } finally { conn.disconnect(); }
            } catch (Exception unavailable) { /* Keep initials while offline. */ }
        },"bitacora-avatar").start();
    }

    static String initials(String name) {
        String[] words=name.trim().split("\\s+");
        if (words[0].isEmpty()) return "B";
        String first=words[0], last=words[words.length-1];
        return (first.substring(0,first.offsetByCodePoints(0,1))+
                (words.length==1?"":last.substring(0,last.offsetByCodePoints(0,1)))).toUpperCase(Locale.ROOT);
    }

    private void item(LinearLayout body,int icon,String title,Runnable action) {
        int color=icon==5?app.colors.warning:icon==0?app.colors.accent:app.colors.text;
        Button row=app.button(body,title,false,action);
        ((LinearLayout.LayoutParams)row.getLayoutParams()).topMargin=dp(4);
        row.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        row.setTextSize(16);
        row.setTextColor(color);
        row.setPadding(dp(14),dp(10),dp(10),dp(10));
        Drawable symbol=new Icon(icon,color);
        symbol.setBounds(0,0,dp(23),dp(23));
        row.setCompoundDrawables(symbol,null,null,null);
        row.setCompoundDrawablePadding(dp(14));
        if (icon!=0) row.setBackgroundColor(Color.TRANSPARENT);
    }

    void open() {
        SharedPreferences prefs=Store.prefs(app);
        String name=Profiles.name(app);
        LinearLayout body=app.column();
        avatar(body,name,prefs.getString("photo",""));
        center(body,name,21,app.colors.text);
        center(body,prefs.getString("google_email","Perfil sin conexión"),14,app.colors.muted);
        View line=new View(app);
        line.setBackgroundColor(app.colors.divider);
        LinearLayout.LayoutParams divider=new LinearLayout.LayoutParams(-1,dp(1));
        divider.setMargins(0,dp(24),0,dp(12));
        body.addView(line,divider);
        item(body,0,"Mi hogar",app::household);
        item(body,1,"Cuentas sin conexión",app::localAccounts);
        item(body,2,"Invitar / Unirse",app::invitations);
        item(body,3,"Cambiar hogar",app::chooseHome);
        item(body,4,"Configuración",app::settings);
        item(body,5,"Cerrar sesión",app::logout);
        app.showScreen("",body);
    }

    void tabs(LinearLayout bottom,int active) {
        bottom.setVisibility(View.VISIBLE);
        bottom.removeAllViews();
        bottom.setBackgroundColor(app.colors.surface);
        bottom.setElevation(dp(5));
        bottom.setPadding(dp(6),dp(6),dp(6),dp(6));
        String[] titles={"Home","Tareas","Calendario"};
        for (int i=0;i<titles.length;i++) {
            int destination=i;
            int color=i==active?app.colors.accent:app.colors.muted;
            TextView link=new TextView(app);
            link.setGravity(Gravity.CENTER);
            link.setText(titles[i]);
            link.setTextSize(13);
            link.setTextColor(color);
            link.setSelected(i==active);
            link.setTypeface(i==active?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
            if (i==active) link.setBackground(app.bg(app.colors.tint));
            Drawable icon=new Icon(i==0?0:i==1?6:9,color);
            icon.setBounds(0,0,dp(23),dp(23));
            link.setCompoundDrawables(null,icon,null,null);
            link.setCompoundDrawablePadding(dp(3));
            link.setPadding(0,dp(7),0,dp(7));
            link.setOnClickListener(v -> app.go(destination));
            bottom.addView(link,new LinearLayout.LayoutParams(0,-2,1));
        }
    }

    private static final class Icon extends Drawable {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int id;
        Icon(int id,int color) {
            this.id=id;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(1.8f);
            paint.setColor(color);
        }
        private void line(Canvas c,float... xy) {
            Path p=new Path();
            p.moveTo(xy[0],xy[1]);
            for(int i=2;i<xy.length;i+=2) p.lineTo(xy[i],xy[i+1]);
            c.drawPath(p,paint);
        }
        @Override public void draw(Canvas c) {
            Rect r=getBounds();
            c.save();
            c.translate(r.left,r.top);
            c.scale(r.width()/24f,r.height()/24f);
            switch(id) {
                case 0 -> line(c,2,11,12,3,22,11,20,10,20,21,14,21,14,14,10,14,10,21,4,21,4,10);
                case 1,2 -> {
                    c.drawCircle(9,7,3.5f,paint);
                    c.drawArc(2,14,16,26,180,180,false,paint);
                    if(id==1) line(c,16,9,18,11,22,6);
                    else { line(c,16,9,22,9); line(c,19,6,19,12); }
                }
                case 3 -> {line(c,3,7,21,7,17,3); line(c,21,17,3,17,7,21);}
                case 4 -> {
                    for(int y=5;y<=19;y+=7) {
                        int x=y==12?8:16;
                        line(c,3,y,x-2,y); line(c,x+2,y,21,y);
                        c.drawCircle(x,y,2,paint);
                    }
                }
                case 5 -> {line(c,11,3,4,3,4,21,11,21); line(c,10,12,22,12); line(c,17,7,22,12,17,17);}
                case 6 -> {c.drawRoundRect(4,2,20,22,3,3,paint); line(c,8,12,11,15,16,9);}
                case 9 -> {
                    c.drawRoundRect(3,5,21,21,3,3,paint);
                    line(c,3,10,21,10); line(c,8,3,8,7); line(c,16,3,16,7);
                    line(c,8,15,9,15); line(c,14,15,15,15);
                }
                default -> {line(c,3,6,21,6);line(c,3,12,21,12);line(c,8,18,21,18);}
            }
            c.restore();
        }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
