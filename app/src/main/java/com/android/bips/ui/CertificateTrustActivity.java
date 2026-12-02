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

import android.app.Activity;
import android.os.Bundle;
import android.print.PrinterId;

import com.android.bips.BuiltInPrintService;
import com.android.bips.ipp.CertificateValidator;
import com.android.bips.ipp.CertificateValidator.Rejection;

/**
 * Opened from the certificate notification. Shows the refused certificate and, only on an explicit
 * confirmation, pins its key and restarts the blocked print job. Not exported.
 */
public class CertificateTrustActivity extends Activity {
    public static final String EXTRA_HOST = "host";
    public static final String EXTRA_PORT = "port";
    public static final String EXTRA_PRINTER_ID = "printer-id";
    public static final String EXTRA_PRINTER_NAME = "printer-name";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        BuiltInPrintService service = BuiltInPrintService.getInstance();
        String host = getIntent().getStringExtra(EXTRA_HOST);
        int port = getIntent().getIntExtra(EXTRA_PORT, -1);
        PrinterId printerId = getIntent().getParcelableExtra(EXTRA_PRINTER_ID, PrinterId.class);
        Rejection rejection = service == null || host == null ? null
                : service.getCertificateValidator().getRejection(host, port);
        if (rejection == null) {
            finish();
            return;
        }

        CertificateTrustDialog.create(this, rejection,
                () -> {
                    CertificateValidator validator = service.getCertificateValidator();
                    validator.trust(rejection, null);
                    service.clearCertificateNotification();
                    if (printerId != null) {
                        service.restartJob(printerId);
                    }
                    finish();
                },
                () -> {
                    service.getCertificateValidator().dismiss(host, port);
                    service.clearCertificateNotification();
                    if (printerId != null) {
                        service.cancelJobs(printerId);
                    }
                    finish();
                }).show();
    }
}
