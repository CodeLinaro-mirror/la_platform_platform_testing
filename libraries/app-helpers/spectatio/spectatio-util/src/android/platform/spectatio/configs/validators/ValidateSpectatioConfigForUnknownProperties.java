/*
 * Copyright (C) 2022 The Android Open Source Project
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

package android.platform.spectatio.configs.validators;

import com.google.gson.Gson;
import com.google.gson.TypeAdapter;
import com.google.gson.TypeAdapterFactory;
import com.google.gson.internal.bind.ReflectiveTypeAdapterFactory;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * {@link ValidateSpectatioConfigForUnknownProperties} is an GSON Type Adaptor Factory for
 * validating the properties in Spectatio JSON Config.
 *
 * <p>GSON by default ignores any extra properties in the JSON configuration. This class ensures
 * that the JSON is checked for unknown properties and throw an exception if any unknown properties
 * are present.
 */
public class ValidateSpectatioConfigForUnknownProperties implements TypeAdapterFactory {
    @Override
    public <T> TypeAdapter<T> create(Gson gson, TypeToken<T> type) {
        TypeAdapter<T> delegate = gson.getDelegateAdapter(this, type);

        if (!(delegate instanceof ReflectiveTypeAdapterFactory.Adapter)) {
            return delegate;
        }

        try {
            // HACK WARNING: This reflection-based monkey patching is totally unsupported.
            //
            // We want to throw an error when the JSON form of an object contains unknown fields.
            // We do that by using reflection to access ReflectiveTypeAdapterFactory internals and
            // replace the map that stores bound fields with a wrapper that throws an exception
            // instead of retuning null when get() is called for a nonexistent key.
            //
            // There is a long-standing feature request for Gson to support this natively,
            // but in the meantime we must commit crimes.
            Object objectWithMap;
            Field f;
            try {
                // Gson 2.14
                Field dataField =
                        ReflectiveTypeAdapterFactory.Adapter.class.getDeclaredField("fieldsData");
                dataField.setAccessible(true);
                objectWithMap = dataField.get(delegate);
                f = objectWithMap.getClass().getDeclaredField("deserializedFields");
            } catch (NoSuchFieldException ex) {
                // Gson 2.10
                objectWithMap = delegate;
                f = ReflectiveTypeAdapterFactory.Adapter.class.getDeclaredField("boundFields");
            }
            f.setAccessible(true);

            Map boundFieldsMap =
                    new LinkedHashMap((Map) f.get(objectWithMap)) {
                        @Override
                        public Object get(Object key) {
                            if (!super.containsKey(key) || super.get(key) == null) {
                                throw new RuntimeException(
                                        String.format(
                                                "Unknown property %s in Spectatio JSON Config.",
                                                key));
                            }
                            return super.get(key);
                        }
                    };

            f.set(objectWithMap, boundFieldsMap);
        } catch (Exception ex) {
            throw new RuntimeException(
                    "Error when monkey patching Gson internals. This may be caused by a Gson"
                        + " upgrade. Please modify ValidateSpectatioConfigForUnknownProperties to"
                        + " support the new version.",
                    ex);
        }

        return delegate;
    }
}
