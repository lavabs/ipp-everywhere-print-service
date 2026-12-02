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

package com.android.bips.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.text.format.DateFormat;

import com.android.bips.R;
import com.android.bips.ipp.CertificateValidator.Reason;
import com.android.bips.ipp.CertificateValidator.Rejection;

import java.util.Date;

/**
 * Shows a refused certificate and lets the user deliberately trust its public key. The default
 * (and cancel) action is not to trust.
 */
final class CertificateTrustDialog {
    private CertificateTrustDialog() {
    }

    /**
     * Build a dialog describing the refused certificate.
     *
     * @param onTrust  called when the user confirms trusting the key
     * @param onCancel called when the user declines or dismisses the dialog
     */
    static AlertDialog create(Context context, Rejection rejection, Runnable onTrust,
            Runnable onCancel) {
        boolean changed = rejection.reason == Reason.PIN_MISMATCH;
        boolean canTrust = rejection.reason != Reason.MALFORMED;

        StringBuilder message = new StringBuilder();
        switch (rejection.reason) {
            case PIN_MISMATCH:
                message.append(context.getString(R.string.cert_trust_reason_changed));
                break;
            case HOSTNAME_MISMATCH:
                message.append(context.getString(R.string.cert_trust_reason_hostname,
                        rejection.host));
                break;
            case MALFORMED:
                message.append(context.getString(R.string.cert_trust_reason_malformed));
                break;
            case NOT_TRUSTED:
            default:
                message.append(context.getString(R.string.cert_trust_reason_untrusted));
                break;
        }
        if (canTrust) {
            message.append("\n\n").append(context.getString(R.string.cert_trust_details,
                    rejection.host + ":" + rejection.port, rejection.subject, rejection.issuer,
                    format(context, rejection.notBefore), format(context, rejection.notAfter),
                    rejection.certificateSha256));
            if (rejection.expired) {
                message.append("\n\n").append(context.getString(R.string.cert_trust_expired));
            }
            if (rejection.selfSigned) {
                message.append("\n").append(context.getString(R.string.cert_trust_self_signed));
            }
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(context)
                .setTitle(changed ? R.string.cert_trust_title_changed
                        : R.string.cert_trust_title_untrusted)
                .setMessage(message.toString())
                .setNegativeButton(android.R.string.cancel, (d, w) -> onCancel.run())
                .setOnCancelListener(d -> onCancel.run());
        if (canTrust) {
            builder.setPositiveButton(changed ? R.string.cert_trust_replace
                    : R.string.cert_trust_accept, (d, w) -> onTrust.run());
        }
        return builder.create();
    }

    private static String format(Context context, Date date) {
        return date == null ? "" : DateFormat.getMediumDateFormat(context).format(date);
    }
}
