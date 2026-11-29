package com.gncbrown.GetMeBack.Car;

import android.content.Intent;

import androidx.annotation.NonNull;
import androidx.car.app.Screen;
import androidx.car.app.Session;

public class GetMeBackCarSession extends Session {

    @NonNull
    @Override
    public Screen onCreateScreen(@NonNull Intent intent) {
        return new GetMeBackMainScreen(getCarContext());
    }
}
