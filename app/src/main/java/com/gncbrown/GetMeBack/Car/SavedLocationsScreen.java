package com.gncbrown.GetMeBack.Car;

import android.content.Intent;
import android.net.Uri;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.CarToast;
import androidx.car.app.Screen;
import androidx.car.app.model.Action;
import androidx.car.app.model.Header;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.ListTemplate;
import androidx.car.app.model.Row;
import androidx.car.app.model.Template;

import com.gncbrown.GetMeBack.Utilities.NamedLocation;
import com.gncbrown.GetMeBack.Utilities.Preferences;
import com.google.android.gms.maps.model.LatLng;

import java.util.List;
import java.util.Locale;

public class SavedLocationsScreen extends Screen {
    private static final String TAG = "SavedLocationsScreen";

    public SavedLocationsScreen(@NonNull CarContext carContext) {
        super(carContext);
    }

    @NonNull
    @Override
    public Template onGetTemplate() {
        Preferences prefs = new Preferences(getCarContext());
        List<NamedLocation> namedLocations = prefs.retrieveNamedLocationsFromPreferences();

        ItemList.Builder listBuilder = new ItemList.Builder();

        if (namedLocations == null || namedLocations.isEmpty()) {
            listBuilder.setNoItemsMessage("No saved locations found");
        } else {
            for (NamedLocation location : namedLocations) {
                LatLng latLng = location.getLatLng();
                String subtitle = String.format(Locale.US, "Lat: %.5f, Lng: %.5f", latLng.latitude, latLng.longitude);

                Row row = new Row.Builder()
                        .setTitle(location.getName())
                        .addText(subtitle)
                        .setOnClickListener(() -> selectSavedLocation(location))
                        .build();

                listBuilder.addItem(row);
            }
        }

        Header header = new Header.Builder()
                .setTitle("Saved Locations")
                .setStartHeaderAction(Action.BACK)
                .build();

        return new ListTemplate.Builder()
                .setSingleList(listBuilder.build())
                .setHeader(header)
                .build();
    }

    private void selectSavedLocation(NamedLocation location) {
        Preferences prefs = new Preferences(getCarContext());
        LatLng latLng = location.getLatLng();

        prefs.saveLatLngToPreferences("DestinationLocation", latLng);
        prefs.saveStringToPreferences("DestinationAddress", location.getName());

        CarToast.makeText(getCarContext(), "Destination set to " + location.getName(), CarToast.LENGTH_SHORT).show();

        Uri uri = Uri.parse("geo:" + latLng.latitude + "," + latLng.longitude
                + "?q=" + latLng.latitude + "," + latLng.longitude);
        Intent intent = new Intent(CarContext.ACTION_NAVIGATE, uri);

        try {
            getCarContext().startCarApp(intent);
        } catch (Exception e) {
            Log.e(TAG, "Error starting navigation for saved location", e);
            CarToast.makeText(getCarContext(), "Unable to start navigation", CarToast.LENGTH_SHORT).show();
        }
    }
}
