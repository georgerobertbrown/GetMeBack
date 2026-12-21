package com.gncbrown.GetMeBack.Car;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.net.Uri;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.CarToast;
import androidx.car.app.Screen;
import androidx.car.app.model.Header;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.ListTemplate;
import androidx.car.app.model.Row;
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

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class GetMeBackMainScreen extends Screen {
    private static final String TAG = "GetMeBackMainScreen";

    private final CarParkingDetector parkingDetector;

    public GetMeBackMainScreen(@NonNull CarContext carContext) {
        super(carContext);
        parkingDetector = new CarParkingDetector(carContext, this::onParkingDetected);
        parkingDetector.startMonitoring();
    }

    private void onParkingDetected() {
        getScreenManager().push(new ParkingPromptScreen(getCarContext()));
    }

    @NonNull
    @Override
    public Template onGetTemplate() {
        Preferences prefs = new Preferences(getCarContext());
        LatLng destLatLng = prefs.retrieveLatLngFromPreferences("DestinationLocation");
        String destAddress = prefs.retrieveStringToPreferences("DestinationAddress");

        ItemList.Builder listBuilder = new ItemList.Builder();

        // Row 1: Current Saved Destination Info
        String destSubtitle;
        if (destLatLng != null && (destLatLng.latitude != 0.0 || destLatLng.longitude != 0.0)) {
            destSubtitle = (destAddress != null && !destAddress.isEmpty()) ? destAddress
                    : String.format(Locale.US, "Lat: %.5f, Lng: %.5f", destLatLng.latitude, destLatLng.longitude);
        } else {
            destSubtitle = "No destination marked yet";
        }

        Row destInfoRow = new Row.Builder()
                .setTitle("Saved Destination")
                .addText(destSubtitle)
                .build();
        listBuilder.addItem(destInfoRow);

        // Row 2: Mark Current Location
        Row markLocationRow = new Row.Builder()
                .setTitle("Mark Current Location")
                .addText("Save current GPS location as your destination")
                .setOnClickListener(this::markCurrentLocation)
                .build();
        listBuilder.addItem(markLocationRow);

        // Row 3: Navigate to Destination
        Row navigateRow = new Row.Builder()
                .setTitle("Navigate to Destination")
                .addText("Get turn-by-turn directions back to saved location")
                .setOnClickListener(this::navigateToDestination)
                .build();
        listBuilder.addItem(navigateRow);

        // Row 4: Saved Locations
        Row savedLocationsRow = new Row.Builder()
                .setTitle("Saved Locations")
                .addText("Choose from saved named places (Home, Work, etc.)")
                .setOnClickListener(() -> getScreenManager().push(new SavedLocationsScreen(getCarContext())))
                .build();
        listBuilder.addItem(savedLocationsRow);

        // Row 5: Test Engine Off Detection Prompt
        Row testPromptRow = new Row.Builder()
                .setTitle("Simulate Engine Off")
                .addText("Trigger the parking spot prompt dialog to test feature")
                .setOnClickListener(() -> getScreenManager().push(new ParkingPromptScreen(getCarContext())))
                .build();
        listBuilder.addItem(testPromptRow);

        Header header = new Header.Builder()
                .setTitle("GetMeBack - Parking & Navigation")
                .build();

        return new ListTemplate.Builder()
                .setSingleList(listBuilder.build())
                .setHeader(header)
                .build();
    }

    private void markCurrentLocation() {
        List<String> requiredPermissions = Arrays.asList(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
        );

        boolean hasFine = ContextCompat.checkSelfPermission(getCarContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean hasCoarse = ContextCompat.checkSelfPermission(getCarContext(), Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;

        if (hasFine || hasCoarse) {
            fetchAndSaveLocation();
        } else {
            getCarContext().requestPermissions(requiredPermissions, (grantedPermissions, rejectedPermissions) -> {
                if (grantedPermissions.contains(Manifest.permission.ACCESS_FINE_LOCATION)
                        || grantedPermissions.contains(Manifest.permission.ACCESS_COARSE_LOCATION)) {
                    fetchAndSaveLocation();
                } else {
                    CarToast.makeText(getCarContext(), "Location permission was denied", CarToast.LENGTH_LONG).show();
                }
            });
        }
    }

    private void fetchAndSaveLocation() {
        CarToast.makeText(getCarContext(), "Acquiring location...", CarToast.LENGTH_SHORT).show();

        FusedLocationProviderClient fusedClient = LocationServices.getFusedLocationProviderClient(getCarContext());
        try {
            fusedClient.getLastLocation().addOnSuccessListener(location -> {
                if (location != null) {
                    saveLocation(location);
                } else {
                    // Fallback to fresh location request
                    requestFreshLocation(fusedClient);
                }
            }).addOnFailureListener(e -> requestFreshLocation(fusedClient));
        } catch (SecurityException e) {
            Log.e(TAG, "Location security exception: " + e.getMessage());
            CarToast.makeText(getCarContext(), "Location access error", CarToast.LENGTH_SHORT).show();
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
                        saveLocation(loc);
                    } else {
                        CarToast.makeText(getCarContext(), "Could not determine location", CarToast.LENGTH_SHORT).show();
                    }
                }
            }, Looper.getMainLooper());
        } catch (SecurityException e) {
            Log.e(TAG, "Request location updates error", e);
        }
    }

    private void saveLocation(@NonNull Location location) {
        LatLng latLng = new LatLng(location.getLatitude(), location.getLongitude());
        Preferences prefs = new Preferences(getCarContext());
        prefs.saveLatLngToPreferences("DestinationLocation", latLng);
        prefs.saveDoubleToPreferences("DestinationAltitude", location.getAltitude());

        CarToast.makeText(getCarContext(), "Parking location saved!", CarToast.LENGTH_SHORT).show();
        invalidate();

        // Resolve address in background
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
                                getCarContext().getMainExecutor().execute(this::invalidate);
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
                            getCarContext().getMainExecutor().execute(this::invalidate);
                        }
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Geocoder error", e);
            }
        }).start();
    }

    private void navigateToDestination() {
        Preferences prefs = new Preferences(getCarContext());
        LatLng destLatLng = prefs.retrieveLatLngFromPreferences("DestinationLocation");

        if (destLatLng == null || (destLatLng.latitude == 0.0 && destLatLng.longitude == 0.0)) {
            CarToast.makeText(getCarContext(), "No destination marked yet", CarToast.LENGTH_SHORT).show();
            return;
        }

        Uri uri = Uri.parse("geo:" + destLatLng.latitude + "," + destLatLng.longitude
                + "?q=" + destLatLng.latitude + "," + destLatLng.longitude);
        Intent intent = new Intent(CarContext.ACTION_NAVIGATE, uri);

        try {
            getCarContext().startCarApp(intent);
        } catch (Exception e) {
            Log.e(TAG, "Error starting navigation", e);
            CarToast.makeText(getCarContext(), "Unable to start navigation", CarToast.LENGTH_SHORT).show();
        }
    }
}
