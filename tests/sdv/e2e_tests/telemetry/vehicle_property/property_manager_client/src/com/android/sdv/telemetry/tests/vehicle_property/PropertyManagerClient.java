/*
 * Copyright (C) 2026 The Android Open Source Project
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

package com.android.sdv.telemetry.tests.vehicle_property;

import android.app.Service;
import android.car.Car;
import android.car.hardware.property.CarPropertyManager;
import android.content.Intent;
import android.os.IBinder;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

public class PropertyManagerClient extends Service {
    private static final String TAG = "TelemetryTestPropManager";

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        final String filePath = intent.getStringExtra("file_path");
        final List<PropertyValueRecord> records = parsePropertyValueRecords(filePath);
        if (records.isEmpty()) {
            Log.w(TAG, "No valid property values found");
            stopSelf();
            return START_NOT_STICKY;
        }

        new Thread(() -> updateProperties(records)).start();
        return START_NOT_STICKY;
    }

    private void updateProperties(List<PropertyValueRecord> records) {
        try {
            Car car = Car.createCar(this);
            CarPropertyManager propertyManager =
                    (CarPropertyManager) car.getCarManager(Car.PROPERTY_SERVICE);
            if (propertyManager == null) {
                Log.e(TAG, "Failed to retrieve CarPropertyManager");
                return;
            }

            long lastTimestampMs = 0;
            for (PropertyValueRecord r : records) {
                long sleepTime = r.mTimestampMs - lastTimestampMs;
                if (sleepTime > 0) {
                    Thread.sleep(sleepTime);
                }
                lastTimestampMs = r.mTimestampMs;

                Log.i(
                        TAG,
                        String.format(
                                "Writing property 0x%X (area: %d, type: %s) ->"
                                        + " value: %s at scheduled time %d ms",
                                r.mPropertyId, r.mAreaId, r.mType, r.mValue, r.mTimestampMs));

                if (!propertyManager.isPropertyAvailable(r.mPropertyId, r.mAreaId)) {
                    Log.w(
                            TAG,
                            String.format(
                                    "Property 0x%X is not available for area %d",
                                    r.mPropertyId, r.mAreaId));
                    continue;
                }

                switch (r.mType) {
                    case "int" -> {
                        int intVal = Integer.parseInt(r.mValue);
                        propertyManager.setIntProperty(r.mPropertyId, r.mAreaId, intVal);
                    }
                    case "boolean" -> {
                        boolean boolVal = Boolean.parseBoolean(r.mValue) || "1".equals(r.mValue);
                        propertyManager.setBooleanProperty(r.mPropertyId, r.mAreaId, boolVal);
                    }
                    case "float" -> {
                        float floatVal = Float.parseFloat(r.mValue);
                        propertyManager.setFloatProperty(r.mPropertyId, r.mAreaId, floatVal);
                    }
                    case "mixed" -> {
                        String[] components = r.mValue.split("\\|", -1);
                        if (components.length != 5) {
                            Log.e(
                                    TAG,
                                    "Invalid mixed value components, expected 5 components: "
                                            + r.mValue);
                            continue;
                        }
                        List<Object> mixedValues = new ArrayList<>();
                        if (!components[0].isEmpty()) {
                            mixedValues.add(components[0]);
                        }
                        if (!components[1].isEmpty()) {
                            mixedValues.add(
                                    Boolean.parseBoolean(components[1])
                                            || "1".equals(components[1]));
                        }
                        addParsedValues(mixedValues, components[2], Integer::parseInt);
                        addParsedValues(mixedValues, components[3], Long::parseLong);
                        addParsedValues(mixedValues, components[4], Float::parseFloat);
                        propertyManager.setProperty(
                                Object[].class, r.mPropertyId, r.mAreaId, mixedValues.toArray());
                    }
                    default -> {
                        Log.w(
                                TAG,
                                String.format(
                                        "Skipping unsupported property type: %s for property"
                                                + " 0x%X",
                                        r.mType, r.mPropertyId));
                    }
                }
            }
            Log.i(TAG, "Successfully updated all properties");
        } catch (Exception e) {
            Log.e(TAG, "Exception in property update thread", e);
        } finally {
            stopSelf();
        }
    }

    private static class PropertyValueRecord implements Comparable<PropertyValueRecord> {
        final long mTimestampMs;
        final int mPropertyId;
        final int mAreaId;
        final String mType;
        final String mValue;

        PropertyValueRecord(
                long timestampMs, int propertyId, int areaId, String type, String value) {
            this.mTimestampMs = timestampMs;
            this.mPropertyId = propertyId;
            this.mAreaId = areaId;
            this.mType = type;
            this.mValue = value;
        }

        @Override
        public int compareTo(PropertyValueRecord o) {
            return Long.compare(this.mTimestampMs, o.mTimestampMs);
        }
    }

    private List<PropertyValueRecord> parsePropertyValueRecords(String filePath) {
        Log.i(TAG, "Parsing property values: " + filePath);

        List<PropertyValueRecord> records = new ArrayList<>();
        if (filePath == null) {
            Log.e(TAG, "Property values file path is null.");
            return records;
        }
        File file = new File(filePath);
        if (!file.exists()) {
            Log.e(TAG, "Property values file does not exist: " + filePath);
            return records;
        }

        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split(",");
                if (parts.length != 5) {
                    Log.e(TAG, "Invalid line, expected 5 tokens: " + line);
                    return new ArrayList<>();
                }
                try {
                    long timestampMs = Long.parseLong(parts[0].trim());
                    int propertyId = parsePropertyId(parts[1].trim());
                    int areaId = Integer.parseInt(parts[2].trim());
                    String type = parts[3].trim();
                    String value = parts[4].trim();
                    records.add(
                            new PropertyValueRecord(timestampMs, propertyId, areaId, type, value));
                } catch (Exception e) {
                    Log.e(TAG, "Failed to parse property value record: " + line, e);
                    return new ArrayList<>();
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error reading property values file: " + filePath, e);
        }
        Collections.sort(records);
        return records;
    }

    private int parsePropertyId(String s) {
        if (s.startsWith("0x")) {
            return (int) Long.parseLong(s.substring(2), 16);
        }
        return Integer.parseInt(s);
    }

    private <T> void addParsedValues(List<Object> list, String input, Function<String, T> parser) {
        if (!input.isEmpty()) {
            for (String part : input.split("\\s+")) {
                list.add(parser.apply(part));
            }
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
