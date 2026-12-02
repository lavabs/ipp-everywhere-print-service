/*
 * Copyright (C) 2024 The Android Open Source Project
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

package com.android.bips.ipp

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.bips.ipp.CertificateValidator.Reason
import com.google.common.truth.Truth.assertThat
import java.io.File
import java.security.cert.CertPathValidator
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.PKIXParameters
import java.security.cert.TrustAnchor
import java.security.cert.X509Certificate
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CertificateValidatorTest {
    private lateinit var store: CertificateStore
    private lateinit var validator: CertificateValidator

    /** Real PKIX path validation against the test CA only, standing in for the system store. */
    private val trustTestCa = CertificateValidator.TrustChecker { chain, _, _ ->
        val anchors = setOf(TrustAnchor(TestCertificates.parse(TestCertificates.CA), null))
        val params = PKIXParameters(anchors).apply { isRevocationEnabled = false }
        val factory = CertificateFactory.getInstance("X.509")
        try {
            CertPathValidator.getInstance("PKIX")
                .validate(factory.generateCertPath(chain.toList().dropLastWhile { it.subjectX500Principal == it.issuerX500Principal && chain.size > 1 }), params)
        } catch (e: java.security.GeneralSecurityException) {
            throw CertificateException(e)
        }
    }

    @Before
    fun setUp() {
        val dir = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "val-" + System.nanoTime())
        dir.mkdirs()
        store = CertificateStore(dir)
        validator = CertificateValidator(store, trustTestCa)
    }

    @After
    fun tearDown() = CertificateValidator.install(null as CertificateValidator?)

    private fun chain(vararg pems: String) = pems.map { TestCertificates.der(it) }.toTypedArray()

    @Test
    fun caSignedChain_forTheRightName_isAccepted() {
        assertThat(validator.validateChain("print.example.com", 443, chain(TestCertificates.LEAF))).isTrue()
        assertThat(validator.getRejection("print.example.com", 443)).isNull()
    }

    @Test
    fun caSignedChain_forAnIpSan_isAccepted() {
        assertThat(validator.validateChain("100.64.0.1", 631, chain(TestCertificates.LEAF))).isTrue()
    }

    @Test
    fun caSignedChain_forTheWrongName_isRefusedAsHostnameMismatch() {
        assertThat(validator.validateChain("other.example.com", 443, chain(TestCertificates.LEAF))).isFalse()
        assertThat(validator.getRejection("other.example.com", 443)!!.reason).isEqualTo(Reason.HOSTNAME_MISMATCH)
    }

    @Test
    fun selfSignedFirstUse_isRefusedUntilTheUserTrustsIt() {
        assertThat(validator.validateChain("printer.example.org", 631, chain(TestCertificates.SELF_SIGNED))).isFalse()
        val rejection = validator.getRejection("printer.example.org", 631)!!
        assertThat(rejection.reason).isEqualTo(Reason.NOT_TRUSTED)
        assertThat(rejection.selfSigned).isTrue()
        assertThat(rejection.certificateSha256).matches("([0-9A-F]{2}:){31}[0-9A-F]{2}")
        assertThat(rejection.subject).contains("printer.example.org")
        assertThat(rejection.alternativeNames).contains("printer.example.org")
        assertThat(store.get("printer.example.org", 631)).isNull()
    }

    @Test
    fun trustingARejection_pinsTheKey_andThenAcceptsIt() {
        validator.validateChain("printer.example.org", 631, chain(TestCertificates.SELF_SIGNED))
        validator.trust(validator.getRejection("printer.example.org", 631), "urn:uuid:5")

        assertThat(store.get("printer.example.org", 631)).isNotNull()
        assertThat(store.hasPinForUuid("urn:uuid:5")).isTrue()
        assertThat(validator.validateChain("printer.example.org", 631, chain(TestCertificates.SELF_SIGNED))).isTrue()
        assertThat(validator.getRejection("printer.example.org", 631)).isNull()
    }

    @Test
    fun pinMatchesByKey_soARenewedCertificateWithTheSameKeyIsAccepted() {
        validator.validateChain("printer.example.org", 631, chain(TestCertificates.SELF_SIGNED))
        validator.trust(validator.getRejection("printer.example.org", 631), null)
        // The same certificate again stands in for a renewal that kept the key
        assertThat(validator.validateChain("printer.example.org", 631, chain(TestCertificates.SELF_SIGNED))).isTrue()
    }

    @Test
    fun aChangedKey_isRefusedAsPinMismatch_andNeverSilentlyReplaced() {
        validator.validateChain("printer.example.org", 631, chain(TestCertificates.SELF_SIGNED))
        validator.trust(validator.getRejection("printer.example.org", 631), null)

        assertThat(validator.validateChain("printer.example.org", 631, chain(TestCertificates.SELF_SIGNED_ROTATED))).isFalse()
        assertThat(validator.validateChain("printer.example.org", 631, chain(TestCertificates.SELF_SIGNED_ROTATED))).isFalse()
        assertThat(validator.getRejection("printer.example.org", 631)!!.reason).isEqualTo(Reason.PIN_MISMATCH)
        // The old key is still the pinned one
        assertThat(validator.validateChain("printer.example.org", 631, chain(TestCertificates.SELF_SIGNED))).isTrue()
    }

    @Test
    fun reTrustingAfterAChange_needsAFreshExplicitDecision() {
        validator.validateChain("printer.example.org", 631, chain(TestCertificates.SELF_SIGNED))
        validator.trust(validator.getRejection("printer.example.org", 631), null)
        validator.validateChain("printer.example.org", 631, chain(TestCertificates.SELF_SIGNED_ROTATED))

        validator.trust(validator.getRejection("printer.example.org", 631), null)

        assertThat(validator.validateChain("printer.example.org", 631, chain(TestCertificates.SELF_SIGNED_ROTATED))).isTrue()
    }

    @Test
    fun aPinOverridesTheSystemStore_aCaSignedCertWithAnotherKeyIsRefused() {
        validator.validateChain("print.example.com", 443, chain(TestCertificates.NO_SAN))
        validator.trust(validator.getRejection("print.example.com", 443), null)

        // The CA-signed leaf for the same name would normally be fine, but the pin wins
        assertThat(validator.validateChain("print.example.com", 443, chain(TestCertificates.LEAF))).isFalse()
        assertThat(validator.getRejection("print.example.com", 443)!!.reason).isEqualTo(Reason.PIN_MISMATCH)
    }

    @Test
    fun aPinForOnePort_doesNotApplyToAnother() {
        validator.validateChain("printer.example.org", 631, chain(TestCertificates.SELF_SIGNED))
        validator.trust(validator.getRejection("printer.example.org", 631), null)

        assertThat(validator.validateChain("printer.example.org", 443, chain(TestCertificates.SELF_SIGNED))).isFalse()
    }

    @Test
    fun certificateWithoutSan_isNotAcceptedByCommonName() {
        assertThat(validator.validateChain("print.example.com", 443, chain(TestCertificates.NO_SAN))).isFalse()
    }

    @Test
    fun expiredCertificate_isRefusedAndFlagged() {
        assertThat(validator.validateChain("old.example.org", 631, chain(TestCertificates.EXPIRED))).isFalse()
        assertThat(validator.getRejection("old.example.org", 631)!!.expired).isTrue()
    }

    @Test
    fun malformedData_isRefused_andCannotBeTrusted() {
        assertThat(validator.validateChain("print.example.com", 443, arrayOf(byteArrayOf(1, 2, 3)))).isFalse()
        val rejection = validator.getRejection("print.example.com", 443)!!
        assertThat(rejection.reason).isEqualTo(Reason.MALFORMED)
        validator.trust(rejection, null)
        assertThat(store.get("print.example.com", 443)).isNull()
    }

    @Test
    fun emptyOrOversizedChains_areRefused() {
        assertThat(validator.validateChain("print.example.com", 443, emptyArray())).isFalse()
        val one = TestCertificates.der(TestCertificates.LEAF)
        assertThat(validator.validateChain("print.example.com", 443, Array(11) { one })).isFalse()
        assertThat(validator.validateChain("print.example.com", 443, arrayOf(ByteArray(100_000)))).isFalse()
        assertThat(validator.validateChain(null, 443, chain(TestCertificates.LEAF))).isFalse()
    }

    @Test
    fun pemEncodedCertificates_areAccepted() {
        val pem = TestCertificates.LEAF.toByteArray()
        assertThat(validator.validateChain("print.example.com", 443, arrayOf(pem))).isTrue()
    }

    @Test
    fun staticEntryPoint_failsClosedWithoutAnInstalledValidator() {
        CertificateValidator.install(null)
        assertThat(CertificateValidator.validate("print.example.com", 443, chain(TestCertificates.LEAF)))
            .isEqualTo(CertificateValidator.REJECT)
    }

    @Test
    fun staticEntryPoint_usesTheInstalledValidator() {
        CertificateValidator.install(validator)
        assertThat(CertificateValidator.validate("print.example.com", 443, chain(TestCertificates.LEAF)))
            .isEqualTo(CertificateValidator.ACCEPT)
        assertThat(CertificateValidator.validate("other.example.com", 443, chain(TestCertificates.LEAF)))
            .isEqualTo(CertificateValidator.REJECT)
    }

    @Test
    fun rejectionLookupByHost_findsAnyPort() {
        validator.validateChain("printer.example.org", 10443, chain(TestCertificates.SELF_SIGNED))
        assertThat(validator.getRejectionForHost("printer.example.org")).isNotNull()
        assertThat(validator.getRejectionForHost("other.example.org")).isNull()
    }
}
