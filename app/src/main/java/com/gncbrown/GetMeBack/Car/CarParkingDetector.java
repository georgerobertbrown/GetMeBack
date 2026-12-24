package com.gncbrown.GetMeBack.Car;

import android.util.Log;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.connection.CarConnection;
import androidx.car.app.hardware.CarHardwareManager;
import androidx.car.app.hardware.common.CarValue;
import androidx.car.app.hardware.common.OnCarDataAvailableListener;
import androidx.car.app.hardware.info.CarInfo;
import androidx.car.app.hardware.info.Speed;
import androidx.lifecycle.Observer;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CarParkingDetector {
    private static final String TAG = "CarParkingDetector";

    public interface ParkingEventListener {
        void onParkingDetected();
    }

    private final CarContext carContext;
    private final ParkingEventListener listener;
    private boolean isListening = false;
    private CarConnection carConnection;
    private ExecutorService speedExecutor;

    private boolean wasVehicleMoving = false;
    private Integer lastConnectionType = null;

    private final OnCarDataAvailableListener<Speed> speedListener = data -> {
        try {
            CarValue<Float> rawSpeed = data.getRawSpeedMetersPerSecond();
            if (rawSpeed != null && rawSpeed.getStatus() == CarValue.STATUS_SUCCESS && rawSpeed.getValue() != null) {
                float currentSpeed = rawSpeed.getValue() * 3.6f; // m/s to km/h
                Log.d(TAG, "Current car speed: " + currentSpeed + " km/h");

                if (currentSpeed > 5.0f) {
                    wasVehicleMoving = true;
                } else if (currentSpeed == 0.0f && wasVehicleMoving) {
                    Log.d(TAG, "Vehicle stopped moving after drive cycle.");
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error processing speed data", e);
        }
    };

    private final Observer<Integer> connectionObserver = connectionType -> {
        Log.d(TAG, "CarConnection state changed: " + connectionType);
        if (lastConnectionType != null && lastConnectionType != CarConnection.CONNECTION_TYPE_NOT_CONNECTED
                && connectionType == CarConnection.CONNECTION_TYPE_NOT_CONNECTED) {
            if (wasVehicleMoving) {
                Log.d(TAG, "Parking detected via car disconnection after motion!");
                triggerParkingEvent();
            }
        }
        lastConnectionType = connectionType;
    };

    public CarParkingDetector(@NonNull CarContext carContext, @NonNull ParkingEventListener listener) {
        this.carContext = carContext;
        this.listener = listener;
    }

    public void startMonitoring() {
        if (isListening) return;
        try {
            CarHardwareManager hardwareManager = (CarHardwareManager) carContext.getCarService(CarContext.HARDWARE_SERVICE);
            if (hardwareManager != null) {
                CarInfo carInfo = hardwareManager.getCarInfo();
                speedExecutor = Executors.newSingleThreadExecutor();
                carInfo.addSpeedListener(speedExecutor, speedListener);
            }

            carConnection = new CarConnection(carContext);
            carConnection.getType().observeForever(connectionObserver);

            isListening = true;
            Log.d(TAG, "Started monitoring for parking events.");
        } catch (Exception e) {
            Log.e(TAG, "Error starting car parking detector: " + e.getMessage());
        }
    }

    public void stopMonitoring() {
        if (!isListening) return;
        try {
            CarHardwareManager hardwareManager = (CarHardwareManager) carContext.getCarService(CarContext.HARDWARE_SERVICE);
            if (hardwareManager != null) {
                CarInfo carInfo = hardwareManager.getCarInfo();
                carInfo.removeSpeedListener(speedListener);
            }

            if (carConnection != null) {
                carConnection.getType().removeObserver(connectionObserver);
                carConnection = null;
            }
            if (speedExecutor != null) {
                speedExecutor.shutdownNow();
                speedExecutor = null;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error stopping car parking detector: " + e.getMessage());
        }
        isListening = false;
    }

    public void triggerParkingEvent() {
        carContext.getMainExecutor().execute(() -> {
            if (listener != null) {
                listener.onParkingDetected();
            }
        });
    }
}
