package app.learnvault

import android.app.Activity
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.credentials.CredentialManagerCallback
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Google sign-in on the phone + the calls to your server that need a signed-in user. */
object Account {

    private fun fail(msg: String): String = JSONObject().put("ok", false).put("msg", msg).toString()

    /** Shows the Google account picker, sends the Google token to your server, keeps the session. done(json) is called once. */
    fun signIn(act: Activity, done: (String) -> Unit) {
        if (!Store.PROXY.startsWith("https://") || Store.GOOGLE_WEB_CLIENT_ID.startsWith("PASTE")) {
            done(fail("Google sign-in is not set up yet")); return
        }
        try {
            val opt = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(Store.GOOGLE_WEB_CLIENT_ID)
                .build()
            val req = GetCredentialRequest.Builder().addCredentialOption(opt).build()
            CredentialManager.create(act).getCredentialAsync(
                act, req, CancellationSignal(), ContextCompat.getMainExecutor(act),
                object : CredentialManagerCallback<GetCredentialResponse, GetCredentialException> {
                    override fun onResult(result: GetCredentialResponse) {
                        val c = result.credential
                        if (c is CustomCredential && c.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                            var gName = ""; var gPhoto = ""
                            val idToken = try {
                                val g = GoogleIdTokenCredential.createFrom(c.data)
                                gName = g.displayName ?: ""
                                gPhoto = g.profilePictureUri?.toString() ?: ""
                                g.idToken
                            } catch (e: Exception) { "" }
                            if (idToken.isEmpty()) { done(fail("Could not read the Google account")); return }
                            Thread {
                                val (code, text) = call("", "POST", "/auth/google", JSONObject().put("idToken", idToken).toString())
                                val j = try { JSONObject(text) } catch (e: Exception) { JSONObject() }
                                if (code == 200 && j.optBoolean("ok")) {
                                    val st = Store(act)
                                    st.session = j.optString("token")
                                    st.uid = j.optString("uid")
                                    done(JSONObject().put("ok", true).put("name", j.optString("name").ifBlank { gName }).put("email", j.optString("email")).put("photo", gPhoto).toString())
                                } else done(fail(if (code == 0) "No internet. Try again." else "Sign-in was not accepted by the server ($code)"))
                            }.start()
                        } else done(fail("Unexpected sign-in answer"))
                    }
                    override fun onError(e: GetCredentialException) {
                        done(fail(if (e is GetCredentialCancellationException) "Sign-in cancelled" else "Google sign-in failed (" + e.type + ")"))
                    }
                })
        } catch (e: Throwable) {
            done(fail("Google sign-in is not available on this phone"))
        }
    }

    /** One call to your server. Returns (http code, body). code 0 = no connection. */
    fun call(session: String, method: String, path: String, body: String): Pair<Int, String> {
        // the sign-in session is a password: it only ever goes to our own https address
        if (!Store.PROXY.startsWith("https://") || !path.startsWith("/")) return Pair(0, "")
        return try {
            val c = URL(Store.PROXY + path).openConnection() as HttpURLConnection
            c.requestMethod = method
            c.connectTimeout = 15000
            c.readTimeout = 30000
            c.setRequestProperty("content-type", "application/json")
            if (session.isNotEmpty()) c.setRequestProperty("authorization", "Bearer $session")
            if (body.isNotEmpty() && method != "GET" && method != "DELETE") {
                c.doOutput = true
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            Pair(code, text)
        } catch (e: Exception) {
            Pair(0, "")
        }
    }
}
