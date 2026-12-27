package com.example.bandwidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.widget.RemoteViews;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class BandWidgetProvider extends AppWidgetProvider {

    private static final String ACTION_CHECK_BAND = "com.example.bandwidget.ACTION_CHECK_BAND";
    private static final Pattern BANDS_PATTERN = Pattern.compile("mBands=\\[([0-9, ]+)\\]");
    private static final Pattern NR_ARFCN_PATTERN = Pattern.compile("mNrArfcn=([0-9]+)");
    private static final Pattern LTE_EARFCN_PATTERN = Pattern.compile("mEarfcn=([0-9]+)");

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            Intent intent = new Intent(context, BandWidgetProvider.class);
            intent.setAction(ACTION_CHECK_BAND);
            PendingIntent pendingIntent = PendingIntent.getBroadcast(
                    context,
                    0,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );

            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_band);
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent);
            appWidgetManager.updateAppWidget(appWidgetId, views);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (!ACTION_CHECK_BAND.equals(intent.getAction())) {
            return;
        }

        final BroadcastReceiver.PendingResult pendingResult = goAsync();
        final Context appContext = context.getApplicationContext();

        new Thread(() -> {
            String message;
            try {
                message = readActiveBands();
            } catch (Exception e) {
                message = "Error: " + e.getMessage();
            }

            final String finalMessage = message;
            new Handler(Looper.getMainLooper()).post(() -> {
                Toast.makeText(appContext, finalMessage, Toast.LENGTH_LONG).show();
                pendingResult.finish();
            });
        }).start();
    }

    private String readActiveBands() throws Exception {
        Process process = Runtime.getRuntime().exec(
                new String[]{"su", "-c", "dumpsys telephony.registry"}
        );

        Set<String> results = new LinkedHashSet<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.contains("mRegistered=YES")) {
                    continue;
                }
                if (line.contains("CellInfoNr:")) {
                    String band = extractBand(line, "5G: n");
                    if (band == null) {
                        String arfcn = extractNumber(line, NR_ARFCN_PATTERN);
                        if (arfcn != null) {
                            band = nrArfcnToBand(Integer.parseInt(arfcn));
                        }
                    }
                    if (band != null) {
                        results.add(band);
                    }
                } else if (line.contains("CellInfoLte:")) {
                    String band = extractBand(line, "4G: B");
                    if (band == null) {
                        String earfcn = extractNumber(line, LTE_EARFCN_PATTERN);
                        if (earfcn != null) {
                            band = lteEarfcnToBand(Integer.parseInt(earfcn));
                        }
                    }
                    if (band != null) {
                        results.add(band);
                    }
                }
            }
        }
        process.waitFor();

        if (results.isEmpty()) {
            return "No active band found";
        }
        return String.join(" | ", results);
    }

    private String extractBand(String line, String prefix) {
        Matcher m = BANDS_PATTERN.matcher(line);
        if (m.find()) {
            String value = m.group(1).replace(" ", "");
            if (!value.isEmpty()) {
                return prefix + value;
            }
        }
        return null;
    }

    private String extractNumber(String line, Pattern pattern) {
        Matcher m = pattern.matcher(line);
        return m.find() ? m.group(1) : null;
    }

    private String nrArfcnToBand(int arfcn) {
        if (arfcn >= 151600 && arfcn <= 160600) return "5G: n28";
        if (arfcn >= 620000 && arfcn <= 653333) return "5G: n78";
        if (arfcn >= 653334 && arfcn <= 680000) return "5G: n77";
        if (arfcn >= 460000 && arfcn <= 480000) return "5G: n40";
        if (arfcn >= 499200 && arfcn <= 537999) return "5G: n41";
        if (arfcn >= 422000 && arfcn <= 434000) return "5G: n1";
        if (arfcn >= 361000 && arfcn <= 376000) return "5G: n3";
        if (arfcn >= 173800 && arfcn <= 178800) return "5G: n5";
        if (arfcn >= 185000 && arfcn <= 192000) return "5G: n8";
        if (arfcn >= 693334 && arfcn <= 733333) return "5G: n79";
        return "5G ARFCN: " + arfcn;
    }

    private String lteEarfcnToBand(int earfcn) {
        if (earfcn >= 0 && earfcn <= 599) return "4G: B1";
        if (earfcn >= 1200 && earfcn <= 1949) return "4G: B3";
        if (earfcn >= 2400 && earfcn <= 2649) return "4G: B5";
        if (earfcn >= 3450 && earfcn <= 3799) return "4G: B8";
        if (earfcn >= 6150 && earfcn <= 6449) return "4G: B20";
        if (earfcn >= 9210 && earfcn <= 9659) return "4G: B28";
        if (earfcn >= 38650 && earfcn <= 39649) return "4G: B40";
        if (earfcn >= 39650 && earfcn <= 41589) return "4G: B41";
        return "4G EARFCN: " + earfcn;
    }
}
