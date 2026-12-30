package xyz.frentzel.custodian.login;

import android.app.Activity;
import android.credentials.CreateCredentialException;
import android.credentials.CreateCredentialRequest;
import android.credentials.CreateCredentialResponse;
import android.credentials.CredentialManager;
import android.credentials.CredentialOption;
import android.credentials.GetCredentialException;
import android.credentials.GetCredentialRequest;
import android.credentials.GetCredentialResponse;
import android.os.Bundle;
import android.os.OutcomeReceiver;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * An app with a login, for the sign-in tests. It runs in the process of the test APK, without the
 * libraries of Custodian. So it is Java, and only uses what Android has: the names in the bundles
 * are those of androidx.credentials. What happens is shown as text, for the test to read.
 */
public class LoginActivity extends Activity {

    private static final String PASSKEY = "androidx.credentials.TYPE_PUBLIC_KEY_CREDENTIAL";
    private static final String KEY = "androidx.credentials.BUNDLE_KEY_";
    private static final String SUBTYPE = "androidx.credentials.BUNDLE_VALUE_SUBTYPE_";

    private TextView status;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 160, 40, 40);
        EditText username = field("Username", View.AUTOFILL_HINT_USERNAME, InputType.TYPE_CLASS_TEXT);
        EditText password = field("Password", View.AUTOFILL_HINT_PASSWORD,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        layout.addView(username);
        layout.addView(password);
        layout.addView(button("Show fields", () ->
                show("fields:" + username.getText() + "/" + password.getText())));
        layout.addView(button("Create passkey", this::createPasskey));
        layout.addView(button("Sign in", this::signIn));
        status = new TextView(this);
        layout.addView(status);
        // The keyboard must not hide anything
        layout.setFocusableInTouchMode(true);
        setContentView(layout);
    }

    private EditText field(String hint, String autofillHint, int type) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setInputType(type);
        field.setAutofillHints(autofillHint);
        field.setShowSoftInputOnFocus(false);
        return field;
    }

    private Button button(String text, Runnable action) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setOnClickListener(view -> {
            show("");
            action.run();
        });
        return button;
    }

    private void show(String text) {
        status.setText(text);
    }

    private Bundle bundle(String subtype, String json) {
        Bundle bundle = new Bundle();
        bundle.putString(KEY + "SUBTYPE", SUBTYPE + subtype);
        bundle.putString(KEY + "REQUEST_JSON", json);
        return bundle;
    }

    private void createPasskey() {
        Bundle data = bundle("CREATE_PUBLIC_KEY_CREDENTIAL_REQUEST",
                "{\"challenge\":\"Y3JlYXRl\",\"rp\":{\"id\":\"login.example\",\"name\":\"Login\"},"
                + "\"user\":{\"id\":\"dXNlcg\",\"name\":\"passkey user\",\"displayName\":\"passkey user\"},"
                + "\"pubKeyCredParams\":[{\"type\":\"public-key\",\"alg\":-7}],"
                + "\"authenticatorSelection\":{\"residentKey\":\"required\",\"userVerification\":\"discouraged\"}}");
        Bundle display = new Bundle();
        display.putCharSequence(KEY + "USER_ID", "passkey user");
        data.putBundle(KEY + "REQUEST_DISPLAY_INFO", display);
        getSystemService(CredentialManager.class).createCredential(this,
                new CreateCredentialRequest.Builder(PASSKEY, data, data)
                        .setIsSystemProviderRequired(false).build(),
                null, getMainExecutor(),
                new OutcomeReceiver<CreateCredentialResponse, CreateCredentialException>() {
                    @Override
                    public void onResult(CreateCredentialResponse response) {
                        show("created:" + response.getData().getString(KEY + "REGISTRATION_RESPONSE_JSON"));
                    }

                    @Override
                    public void onError(CreateCredentialException e) {
                        show("error:" + e.getType() + " " + e.getMessage());
                    }
                });
    }

    /** With a password or a passkey, as sites ask */
    private void signIn() {
        Bundle passkey = bundle("GET_PUBLIC_KEY_CREDENTIAL_OPTION",
                "{\"challenge\":\"Z2V0\",\"rpId\":\"login.example\",\"allowCredentials\":[],"
                + "\"userVerification\":\"discouraged\"}");
        GetCredentialRequest request = new GetCredentialRequest.Builder(new Bundle())
                .addCredentialOption(new CredentialOption.Builder(
                        "android.credentials.TYPE_PASSWORD_CREDENTIAL", new Bundle(), new Bundle()).build())
                .addCredentialOption(new CredentialOption.Builder(PASSKEY, passkey, passkey).build())
                .build();
        getSystemService(CredentialManager.class).getCredential(this, request,
                null, getMainExecutor(),
                new OutcomeReceiver<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse response) {
                        Bundle data = response.getCredential().getData();
                        String json = data.getString(KEY + "AUTHENTICATION_RESPONSE_JSON");
                        show(json != null ? "passkey:" + json
                                : "password:" + data.getString(KEY + "ID") + "/" + data.getString(KEY + "PASSWORD"));
                    }

                    @Override
                    public void onError(GetCredentialException e) {
                        show("error:" + e.getType() + " " + e.getMessage());
                    }
                });
    }
}
