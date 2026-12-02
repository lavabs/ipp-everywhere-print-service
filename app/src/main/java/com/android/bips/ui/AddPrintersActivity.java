/*
 * Copyright (C) 2016 The Android Open Source Project
 * Copyright (C) 2016 Mopria Alliance, Inc.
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

import android.Manifest;
import android.app.ActionBar;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.MenuItem;

import com.android.bips.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Launched by system in response to an Add Printer request
 */
public class AddPrintersActivity extends Activity {
    private static final String PERMISSION_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK";
    private static final int REQUEST_PERMISSIONS = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getFragmentManager().beginTransaction()
                .replace(android.R.id.content, new AddPrintersFragment())
                .commit();

        ActionBar actionBar = getActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
        }

        ViewUtil.setWindowInsetsListener(getWindow().getDecorView(), this);

        if (savedInstanceState == null) {
            requestPermissionsWithRationale();
        }
    }

    /**
     * Ask for the two runtime permissions this app can use, after explaining why. Both are
     * optional: without local-network access only printers outside the local network (and none
     * found by multicast DNS) work, and without notifications the certificate prompt is not shown.
     */
    private void requestPermissionsWithRationale() {
        List<String> missing = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 37 && checkSelfPermission(PERMISSION_LOCAL_NETWORK)
                != PackageManager.PERMISSION_GRANTED) {
            missing.add(PERMISSION_LOCAL_NETWORK);
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (missing.isEmpty()) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.permissions_rationale_title)
                .setMessage(R.string.permissions_rationale)
                .setNegativeButton(R.string.permissions_not_now, null)
                .setPositiveButton(R.string.permissions_continue, (d, w) ->
                        requestPermissions(missing.toArray(new String[0]), REQUEST_PERMISSIONS))
                .show();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        switch (item.getItemId()) {
            // Respond to the action bar's Up/Home button
            case android.R.id.home:
                finish();
                return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
