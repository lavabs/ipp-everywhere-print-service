/*
 * Copyright (C) 2019 The Android Open Source Project
 * Modified 2026 by LavaBS for the IPP Everywhere Print Service; see the git history.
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

import android.app.ActionBar;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.IBinder;
import android.print.PrintJobInfo;
import android.print.PrinterId;
import android.printservice.PrintService;
import android.util.Log;
import android.view.MenuItem;
import android.widget.Toast;

import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import com.android.bips.BuiltInPrintService;
import com.android.bips.R;
import com.android.bips.discovery.DiscoveredPrinter;
import com.android.bips.discovery.Discovery;


/**
 * Launched by system in response to a "More Options" request while tracking a printer.
 */
public class MoreOptionsActivity extends FragmentActivity implements ServiceConnection,
        Discovery.Listener {
    private static final String TAG = MoreOptionsActivity.class.getSimpleName();

    private static final boolean DEBUG = false;

    private BuiltInPrintService mPrintService;
    PrinterId mPrinterId;
    DiscoveredPrinter mPrinter;
    public static final String EXTRA_PRINTER_ID = "EXTRA_PRINTER_ID";
    private static final String TAG_PRINTER_INFORMATION_FRAGMENT = "printer_information_fragment";
    private PrinterInformationViewModel mPrinterInformationViewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getIntent().hasExtra(PrintService.EXTRA_PRINT_JOB_INFO)) {
            PrintJobInfo jobInfo = getIntent().getParcelableExtra(
                    PrintService.EXTRA_PRINT_JOB_INFO, PrintJobInfo.class);
            mPrinterId = jobInfo.getPrinterId();
        } else if (getIntent().hasExtra(EXTRA_PRINTER_ID)) {
            mPrinterId = getIntent().getParcelableExtra(EXTRA_PRINTER_ID, PrinterId.class);
        } else {
            if (DEBUG) Log.i(TAG, "No job info or printer info to show. Exiting.");
            finish();
            return;
        }
        ActionBar actionBar = getActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
        }
        setContentView(R.layout.combined_info_recs);
        mPrinterInformationViewModel =
                new ViewModelProvider(this).get(PrinterInformationViewModel.class);
        getSupportFragmentManager().popBackStack(null,
                FragmentManager.POP_BACK_STACK_INCLUSIVE);
        setTitle(R.string.information);

        ViewUtil.setWindowInsetsListener(getWindow().getDecorView(), this);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        switch (item.getItemId()) {
            case android.R.id.home:
                finish();
                return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onStart() {
        super.onStart();
        bindService(new Intent(this, BuiltInPrintService.class), this,
                Context.BIND_AUTO_CREATE);
    }

    @Override
    protected void onStop() {
        super.onStop();

        if (mPrintService != null) {
            mPrinterInformationViewModel.stopPrinterStatusMonitor(mPrintService);
            mPrintService.getDiscovery().stop(this);
        }
        unbindService(this);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
    }

    @Override
    public void onServiceConnected(ComponentName name, IBinder service) {
        mPrintService = BuiltInPrintService.getInstance();
        mPrintService.getDiscovery().start(this);
    }

    @Override
    public void onServiceDisconnected(ComponentName name) {
        mPrintService = null;
    }

    @Override
    public void onPrinterFound(DiscoveredPrinter printer) {
        if (printer.getUri().toString().equals(mPrinterId.getLocalId())) {
            // We discovered a printer matching the job's PrinterId, so show recommendations
            loadPrinterInfoFragment(printer);
        }
    }

    private void loadPrinterInfoFragment(DiscoveredPrinter printer) {
        mPrinter = printer;
        setTitle(mPrinter.name);
        if (printer.path != null) {
            mPrinterInformationViewModel.getPrinterStatus(printer.path, mPrintService);
        } else {
            mPrinterInformationViewModel.setPrinterUnavailableLiveData(true);
        }
        // No need for continued discovery after we find the printer.
        mPrintService.getDiscovery().stop(this);
        if (getSupportFragmentManager().findFragmentByTag(TAG_PRINTER_INFORMATION_FRAGMENT)
                == null) {
            PrinterInformationFragment informationFragment = new PrinterInformationFragment();
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.fragment_container, informationFragment,
                            TAG_PRINTER_INFORMATION_FRAGMENT)
                    .commit();
        }
        mPrintService.getCapabilitiesCache().request(mPrinter, true,
                capabilities -> {
                    if (capabilities != null) {
                        mPrinterInformationViewModel.setPrinterCapsLiveData(capabilities);
                    } else {
                        mPrinterInformationViewModel.setPrinterUnavailableLiveData(true);
                        Toast.makeText(mPrintService, R.string.failed_printer_connection,
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    @Override
    public void onPrinterLost(DiscoveredPrinter printer) {
        // Ignore
    }
}
