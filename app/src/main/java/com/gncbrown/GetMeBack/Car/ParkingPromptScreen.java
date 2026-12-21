package com.gncbrown.GetMeBack.Car;

import android.Manifest;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.CarToast;
import androidx.car.app.Screen;
import androidx.car.app.model.Action;
import androidx.car.app.model.CarColor;
import androidx.car.app.model.Header;
import androidx.car.app.model.MessageTemplate;
import androidx.car.app.model.Template;
import androidx.core.content.ContextCompat;

import com.gncbrown.GetMeBack.Utilities.Preferences;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.maps.model.LatLng;

import java.util.List;
import java.util.Locale;

public class ParkingPromptScreen extends Screen {
    private static final String TAG = "ParkingPromptScreen";

    public ParkingPromptScreen(@NonNull CarContext carContext) {
        super(carContext);
    }

    @NonNull
    @Override
    public Template onGetTemplate() {
        Action saveAction = new Action.Builder()
                .setTitle("Save Location")
                .setBackgroundColor(CarColor.GREEN)
                .setOnClickListener(this::saveParkingLocation)
                .build();

        Action dismissAction = new Action.Builder()
                .setTitle("Dismiss")
                .setOnClickListener(this::finishPrompt)
                .build();

        Header header = new Header.Builder()
                .setTitle("Parked Spot Detected")
                .build();

        return new MessageTemplate.Builder("Vehicle turned off. Would you like to save your current location as your parked spot?")
                .setHeader(header)
                .addAction(saveAction)
                .addAction(dismissAction)
                .build();
    }

    private void saveParkingLocation() {
        if (ContextCompat.checkSelfPermission(getCarContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            CarToast.makeText(getCarContext(), "Location permission required", CarToast.LENGTH_LONG).show();
            finishPrompt();
            return;
        }

        CarToast.makeText(getCarContext(), "Saving parking spot...", CarToast.LENGTH_SHORT).show();

        FusedLocationProviderClient fusedClient = LocationServices.getFusedLocationProviderClient(getCarContext());
        try {
            fusedClient.getLastLocation().addOnSuccessListener(location -> {
                if (location != null) {
                    saveLocationAndFinish(location);
                } else {
                    requestFreshLocation(fusedClient);
                }
            }).addOnFailureListener(e -> requestFreshLocation(fusedClient));
        } catch (SecurityException e) {
            Log.e(TAG, "Location security exception: " + e.getMessage());
            finishPrompt();
        }
    }

    private void requestFreshLocation(FusedLocationProviderClient fusedClient) {
        try {
            LocationRequest request = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2000)
                    .setMaxUpdates(1)
                    .build();

            fusedClient.requestLocationUpdates(request, new LocationCallback() {
                @Override
                public void onLocationResult(@NonNull LocationResult locationResult) {
                    Location loc = locationResult.getLastLocation();
                    if (loc != null) {
                        saveLocationAndFinish(loc);
                    } else {
                        CarToast.makeText(getCarContext(), "Could not determine location", CarToast.LENGTH_SHORT).show();
                        finishPrompt();
                    }
                }
            }, Looper.getMainLooper());
        } catch (SecurityException e) {
            Log.e(TAG, "Request fresh location error", e);
            finishPrompt();
        }
    }

    private void saveLocationAndFinish(@NonNull Location location) {
        LatLng latLng = new LatLng(location.getLatitude(), location.getLongitude());
        Preferences prefs = new Preferences(getCarContext());
        prefs.saveLatLngToPreferences("DestinationLocation", latLng);
        prefs.saveDoubleToPreferences("DestinationAltitude", location.getAltitude());

        CarToast.makeText(getCarContext(), "Parking spot saved!", CarToast.LENGTH_SHORT).show();

        new Thread(() -> {
            try {
                Geocoder geocoder = new Geocoder(getCarContext(), Locale.getDefault());
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    geocoder.getFromLocation(latLng.latitude, latLng.longitude, 1, addresses -> {
                        if (addresses != null && !addresses.isEmpty()) {
                            Address addr = addresses.get(0);
                            String addressStr = addr.getAddressLine(0);
                            if (addressStr != null && !addressStr.isEmpty()) {
                                prefs.saveStringToPreferences("DestinationAddress", addressStr);
                            }
                        }
                    });
                } else {
                    List<Address> addresses = geocoder.getFromLocation(latLng.latitude, latLng.longitude, 1);
                    if (addresses != null && !addresses.isEmpty()) {
                        Address addr = addresses.get(0);
                        String addressStr = addr.getAddressLine(0);
                        if (addressStr != null && !addressStr.isEmpty()) {
                            prefs.saveStringToPreferences("DestinationAddress", addressStr);
                        }
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Geocoder error", e);
            }
        }).start();

        finishPrompt();
    }

    private void finishPrompt() {
        getScreenManager().pop();
    }
}
