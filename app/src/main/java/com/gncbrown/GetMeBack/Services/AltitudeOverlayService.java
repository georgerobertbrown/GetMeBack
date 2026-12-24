package com.gncbrown.GetMeBack.Services;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;

import com.gncbrown.GetMeBack.R;

public class AltitudeOverlayService extends Service {
    private static final String TAG = "AltitudeOverlayService";

    private WindowManager windowManager;
    private View overlayView;
    private TextView altitudeText;
    private LocationManager locationManager;
    private LocationListener locationListener;

    private static final String CHANNEL_ID = "altitude_overlay_channel";
    public static final String EXTRA_DESTINATION_ALTITUDE = "com.gncbrown.GetMeBack.Services.EXTRA_DESTINATION_ALTITUDE";
    private static final double DEFAULT_DESTINATION_ALTITUDE = 0.0; // Default if not found
    private double destinationAltitude = DEFAULT_DESTINATION_ALTITUDE; // Variable to store the received double
    @Override
    public void onCreate() {
        super.onCreate();

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "Location permission not granted; stopping AltitudeOverlayService.");
            stopSelf();
            return;
        }

        createNotificationChannelAndForeground();

        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        overlayView = LayoutInflater.from(this).inflate(R.layout.overlay_altitude, null);
        altitudeText = overlayView.findViewById(R.id.altitudeText);

        final WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ?
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY :
                        WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );

        params.gravity = Gravity.TOP | Gravity.START;
        params.x = 50;
        params.y = 600;

        windowManager.addView(overlayView, params);

        overlayView.setOnTouchListener(new View.OnTouchListener() {
            private int initialX, initialY;
            private float initialTouchX, initialTouchY;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = params.x;
                        initialY = params.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        params.x = initialX + (int) (event.getRawX() - initialTouchX);
                        params.y = initialY + (int) (event.getRawY() - initialTouchY);
                        windowManager.updateViewLayout(overlayView, params);
                        return true;
                }
                return false;
            }
        });

        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        locationListener = new LocationListener() {
            @Override
            public void onLocationChanged(@NonNull Location location) {
                double altitude = Double.NaN;
                if (location.hasAltitude()) {
                    altitude = location.getAltitude();
                }
                double delta = destinationAltitude - altitude;
                String direction = "Δ" + (delta > 0 ? "↑" : "↓") + String.format("%.2fm", Math.abs(delta));
                String text = location.hasAltitude() ? String.format("Alt: %.2fm %s", altitude, direction)
                        : "Alt: n/a";
                altitudeText.setText(text);
            }

            @Override public void onProviderEnabled(@NonNull String provider) {}
            @Override public void onProviderDisabled(@NonNull String provider) {}
            @Override public void onStatusChanged(String provider, int status, android.os.Bundle extras) {}
        };

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            try {
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 1, locationListener);
            } catch (Exception e) {
                e.printStackTrace();
            }
        } else {
            altitudeText.setText("Alt: permission needed");
        }
    }

    private void createNotificationChannelAndForeground() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "Altitude Overlay", NotificationManager.IMPORTANCE_LOW);
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.createNotificationChannel(channel);
        }

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Altitude Overlay")
                .setContentText("Showing altitude overlay")
                .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();

        int fgsType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                ? ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                : 0;
        ServiceCompat.startForeground(this, 1, notification, fgsType);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.d(TAG, "Service onStartCommand");

        // --- RETRIEVE THE DOUBLE EXTRA HERE ---
        if (intent != null) {
            // Use the same key that was used in putExtra()
            // Provide a default value in case the extra is not found
            destinationAltitude = intent.getDoubleExtra(EXTRA_DESTINATION_ALTITUDE, DEFAULT_DESTINATION_ALTITUDE);
            Log.d(TAG, "Received destination altitude from intent: " + destinationAltitude);
        } else {
            // Handle the case where the intent is null (e.g., service restarted by system)
            // You might want to use a previously stored value or a sensible default
            Log.w(TAG, "Intent was null in onStartCommand, using stored/default destination altitude: " + destinationAltitude);
        }

        // If you need to update the UI immediately with the new destinationAltitude, do it here.
        // For example, if the locationListener hasn't fired yet, you might want to update the target part of the text.
        String initialText = "Alt: waiting...";
        if(altitudeText != null) altitudeText.setText(initialText);

        // The call to startForeground is now in createNotificationChannelAndForeground(),
        // which is called from onCreate(). Ensure that method handles the foreground service logic.

        return START_STICKY; // Or your desired restart behavior
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (overlayView != null) {
            windowManager.removeView(overlayView);
        }
        if (locationManager != null && locationListener != null) {
            locationManager.removeUpdates(locationListener);
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
