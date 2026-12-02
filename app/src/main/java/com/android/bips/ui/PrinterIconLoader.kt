/*
 * Copyright (C) 2026 Adam Kolakowski / LavaBS
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.bips.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.android.bips.ipp.CertificateValidator
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URL
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509ExtendedTrustManager

/**
 * Downloads the printer's icon. The icon URL comes from the printer and is therefore untrusted:
 * it is only fetched from the printer's own host, never with credentials or redirects, over TLS
 * that goes through the same certificate validator as printing, and with a size limit.
 */
object PrinterIconLoader {
    private const val MAX_BYTES = 1_000_000
    private const val MAX_DIMENSION = 2048
    private const val TIMEOUT_MILLIS = 5000

    /** Whether the printer is allowed to point us at [icon]. */
    @JvmStatic
    fun isAllowed(icon: URL, printerUri: Uri): Boolean {
        val printerHost = printerUri.host ?: return false
        if (icon.host.isNullOrEmpty() || !icon.host.equals(printerHost, ignoreCase = true)) {
            return false
        }
        if (icon.userInfo != null) {
            return false
        }
        return when (icon.protocol.lowercase()) {
            "https" -> true
            "http" -> printerUri.scheme.equals("ipp", ignoreCase = true)
            else -> false
        }
    }

    /** Fetch and decode the icon, or return null if it is refused or fails in any way. */
    fun fetch(iconUri: String, printerUri: Uri, validator: CertificateValidator?): Bitmap? {
        val url = try {
            URL(iconUri)
        } catch (e: IOException) {
            return null
        }
        if (!isAllowed(url, printerUri)) {
            return null
        }
        var connection: HttpURLConnection? = null
        try {
            connection = url.openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            if (connection is HttpsURLConnection) {
                if (validator == null) {
                    return null
                }
                val context = SSLContext.getInstance("TLS")
                context.init(null, arrayOf<TrustManager>(ValidatorTrustManager(validator)), null)
                connection.sslSocketFactory = context.socketFactory
                // The trust manager has already checked the host name against the certificate
                connection.hostnameVerifier = HostnameVerifier { _, _ -> true }
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return null
            }
            val data = connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    if (out.size() + n > MAX_BYTES) return null
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            }
            return decode(data)
        } catch (e: IOException) {
            return null
        } catch (e: java.security.GeneralSecurityException) {
            return null
        } catch (e: IllegalStateException) {
            return null
        } finally {
            connection?.disconnect()
        }
    }

    /** Decode image bytes, refusing anything larger than [MAX_DIMENSION] pixels per side. */
    @JvmStatic
    fun decode(data: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0 ||
            bounds.outWidth > MAX_DIMENSION || bounds.outHeight > MAX_DIMENSION
        ) {
            return null
        }
        return BitmapFactory.decodeByteArray(data, 0, data.size)
    }

    /**
     * Sends the chain to [CertificateValidator], using the host and port of the connection. This
     * is a custom trust manager on purpose: it is the same decision as for printing (pins, then
     * the system store, strict names), and every other path throws.
     */
    @SuppressLint("CustomX509TrustManager")
    private class ValidatorTrustManager(private val validator: CertificateValidator) :
        X509ExtendedTrustManager() {
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket?) {
            val session = (socket as? SSLSocket)?.handshakeSession
                ?: throw CertificateException("No handshake session")
            val host = session.peerHost ?: throw CertificateException("No peer host")
            val encoded = Array(chain.size) { chain[it].encoded }
            if (!validator.validateChain(host, session.peerPort, encoded)) {
                throw CertificateException("Certificate not trusted")
            }
        }

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine?) =
            throw CertificateException("Unsupported")

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) =
            throw CertificateException("Unsupported")

        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket?) =
            throw CertificateException("Not a server")

        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine?) =
            throw CertificateException("Not a server")

        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
            throw CertificateException("Not a server")

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
}
