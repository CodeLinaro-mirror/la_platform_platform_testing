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

package android.platform.spectatio.configs.validators;

import static com.google.common.truth.Truth.assertThat;

import static org.junit.Assert.assertThrows;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/** Unit tests for {@link ValidateSpectatioConfigForUnknownProperties}. */
@RunWith(JUnit4.class)
public class ValidateSpectatioConfigForUnknownPropertiesTest {

    private Gson mGson;

    // A simple class to deserialize into for testing
    private static class TestConfig {
        @SerializedName("valid_property")
        String mValidProperty;

        @SerializedName("another_valid_property")
        int mAnotherValidProperty;
    }

    // Nested class to test recursive validation
    private static class ParentConfig {
        @SerializedName("child")
        TestConfig mChild;

        @SerializedName("parent_property")
        String mParentProperty;
    }

    @Before
    public void setUp() {
        mGson =
                new GsonBuilder()
                        .registerTypeAdapterFactory(
                                new ValidateSpectatioConfigForUnknownProperties())
                        .create();
    }

    @Test
    public void testDeserialize_onlyValidProperties_succeeds() {
        String json =
                """
                { "valid_property": "value", "another_valid_property": 42 }
                """;
        TestConfig config = mGson.fromJson(json, TestConfig.class);
        assertThat(config).isNotNull();
        assertThat(config.mValidProperty).isEqualTo("value");
        assertThat(config.mAnotherValidProperty).isEqualTo(42);
    }

    @Test
    public void testDeserialize_unknownProperty_throwsException() {
        String json =
                """
                { "valid_property": "value", "unknown_property": "error" }
                """;
        RuntimeException exception =
                assertThrows(
                        RuntimeException.class,
                        () -> {
                            mGson.fromJson(json, TestConfig.class);
                        });
        assertThat(exception.getMessage())
                .contains("Unknown property unknown_property in Spectatio JSON Config.");
    }

    @Test
    public void testDeserialize_nestedUnknownProperty_throwsException() {
        String json =
                """
                {
                    "parent_property": "parent_val",
                    "child": {
                        "valid_property": "value",
                        "unknown_child_property": "error"
                    }
                }
                """;
        RuntimeException exception =
                assertThrows(
                        RuntimeException.class,
                        () -> {
                            mGson.fromJson(json, ParentConfig.class);
                        });
        assertThat(exception.getMessage())
                .contains("Unknown property unknown_child_property in Spectatio JSON Config.");
    }
}
