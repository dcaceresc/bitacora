package com.dccstudio.bitacora;

import android.accounts.Account;
import android.content.*;
import com.google.android.gms.auth.api.identity.*;
import com.google.android.gms.common.api.Scope;
import com.google.android.gms.tasks.Tasks;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;

final class DriveAuth {
    private static AuthorizationRequest request(String email) {
        return AuthorizationRequest.builder().setAccount(new Account(email,"com.google"))
                .setRequestedScopes(Arrays.asList(
                    new Scope("https://www.googleapis.com/auth/drive.appdata"),
                    new Scope("https://www.googleapis.com/auth/drive.file"))).build();
    }

    static void start(MainActivity a, String email) {
        Identity.getAuthorizationClient(a).authorize(request(email)).addOnSuccessListener(result -> {
            if (a.isDestroyed()) return;
            if (!result.hasResolution()) {
                a.driveGranted(email);
                return;
            }
            try {
                a.startIntentSenderForResult(result.getPendingIntent().getIntentSender(),
                        MainActivity.DRIVE_AUTH,null,0,0,0);
            } catch (IntentSender.SendIntentException e) { a.message("No se pudo abrir Google Drive."); }
        }).addOnFailureListener(e -> a.message("No se pudo autorizar Drive. Revisa internet y la cuenta."));
    }

    static boolean accepted(MainActivity a,Intent data) {
        try {
            return Identity.getAuthorizationClient(a).getAuthorizationResultFromIntent(data).getAccessToken()!=null;
        } catch (Exception e) { return false; }
    }

    static String token(Context c,String email) throws Exception {
        AuthorizationResult result=Tasks.await(Identity.getAuthorizationClient(c).authorize(request(email)),
                25,TimeUnit.SECONDS);
        if (result.hasResolution() || result.getAccessToken()==null) throw new SecurityException();
        return result.getAccessToken();
    }
}
