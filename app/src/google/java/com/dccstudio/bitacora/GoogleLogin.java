package com.dccstudio.bitacora;

import androidx.credentials.*;
import androidx.credentials.exceptions.ClearCredentialException;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;

final class GoogleLogin {
    static final boolean ENABLED = true;

    static void start(MainActivity activity) {
        GetSignInWithGoogleOption option = new GetSignInWithGoogleOption.Builder(
                activity.getString(R.string.web_client_id)).build();
        GetCredentialRequest request = new GetCredentialRequest.Builder()
                .addCredentialOption(option).build();
        CredentialManager.create(activity).getCredentialAsync(activity, request, null,
                activity::runOnUiThread, new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override public void onResult(GetCredentialResponse result) {
                        Credential credential = result.getCredential();
                        if (GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(credential.getType())) {
                            GoogleIdTokenCredential account;
                            try {
                                account = GoogleIdTokenCredential.createFrom(credential.getData());
                            } catch (Exception invalidCredential) {
                                // The Kotlin parser does not declare its checked exception to Java.
                                activity.message("No se pudo leer la cuenta de Google.");
                                return;
                            }
                            activity.profile(account.getId(), account.getDisplayName(),account.getProfilePictureUri());
                            return;
                        }
                        activity.message("Google no devolvió una cuenta válida.");
                    }

                    @Override public void onError(GetCredentialException error) {
                        if (!(error instanceof GetCredentialCancellationException))
                            activity.message("No se pudo iniciar sesión. Revisa internet y la configuración de Google.");
                    }
                });
    }

    static void signOut(MainActivity activity) {
        activity.profile(null,null,null);
        CredentialManager.create(activity).clearCredentialStateAsync(new ClearCredentialStateRequest(),
                null, activity::runOnUiThread, new CredentialManagerCallback<Void, ClearCredentialException>() {
                    @Override public void onResult(Void result) {}
                    @Override public void onError(ClearCredentialException error) {
                        activity.message("Sesión local cerrada. Google no pudo limpiar su selección de cuenta.");
                    }
                });
    }
}
