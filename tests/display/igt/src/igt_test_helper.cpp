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

#include "include/igt_test_helper.h"

#include <android-base/logging.h>
#include <gtest/gtest.h>

#include <array>
#include <cctype>
#include <cstdio>
#include <cstdlib>
#include <memory>
#include <optional>
#include <sstream>

namespace igt {
namespace {
enum class TestResult { kPass, kFail, kSkip, kUnknown };

std::optional<std::string> runCommand(std::string cmd,
                                      bool add_vkms_env = false) {
  if (add_vkms_env)
    cmd = "IGT_FORCE_DRIVER=vkms " + cmd;

  // Gtest runs from root /, so the command should start from there.
  std::unique_ptr<FILE, decltype(&pclose)> pipe(popen(cmd.c_str(), "r"),
                                                pclose);
  if (!pipe) {
    ADD_FAILURE() << "popen() failed! Could not find or run the binary.";
    return std::nullopt;
  }

  std::array<char, 128> buffer;
  std::string result;
  while (fgets(buffer.data(), buffer.size(), pipe.get()) != nullptr) {
    result += buffer.data();
  }
  return result;
}

TestResult getSubtestTestResultFromLog(const std::string &log,
                                       const std::string &subTestName) {
  std::string prefix;
  // Some subtests are created through regexes with *, so we can't match the
  // subtest name directly. For these, we look for a generic result string.
  if (subTestName.find('*') == std::string::npos) {
    prefix = "Subtest " + subTestName + ": ";
  }

  // The order of checks is important. A single failure should fail the whole
  // group. A success is better than a skip.
  const std::array<std::pair<const char *, TestResult>, 3> kResultChecks = {{
      {"FAIL", TestResult::kFail},
      {"SUCCESS", TestResult::kPass},
      {"SKIP", TestResult::kSkip},
  }};

  for (const auto &[resultStr, resultEnum] : kResultChecks) {
    if (log.find(prefix + resultStr) != std::string::npos) {
      return resultEnum;
    }
  }

  return TestResult::kUnknown;
}

TestResult getTestResultFromLog(std::string &log) {
  std::string lowerLog = log;
  std::for_each(lowerLog.begin(), lowerLog.end(), [](char &c) { c = ::tolower(c); });

  // Count result markers from IGT output. A marker is only counted when it is
  // either a subtest result ("Subtest foo: SUCCESS") or a bare result line
  // printed by igt_simple_main ("SUCCESS (0.041s)"). Requiring the marker to
  // follow ": " or start a line avoids false matches from informational text
  // such as "rtcwake test failed with 1" when the subtest result is SKIP.
  const auto countResults = [&lowerLog](std::string_view marker) {
    int count = 0;
    size_t pos = 0;

    while ((pos = lowerLog.find(marker, pos)) != std::string::npos) {
      const bool atLineStart = (pos == 0) || lowerLog[pos - 1] == '\n';
      const bool afterColon = (pos >= 2) && lowerLog[pos - 2] == ':' &&
                              lowerLog[pos - 1] == ' ';
      // Require a trailing word boundary so "fail" does not match inside
      // "failed"/"failure" (which would cause a false FAIL/SKIP/SUCCESS).
      const size_t end = pos + marker.size();
      const bool wordBoundary =
          (end == lowerLog.size()) ||
          !std::isalpha(static_cast<unsigned char>(lowerLog[end]));
      if ((atLineStart || afterColon) && wordBoundary)
        count++;
      pos += marker.size();
    }

    return count;
  };

  const int failCount = countResults("fail");
  const int successCount = countResults("success");
  const int skipCount = countResults("skip");

  LOG(INFO) << "IGT Binary Execution Summary: Fails=" << failCount
            << ", Successes=" << successCount << ", Skips=" << skipCount;

  if (failCount > 0) {
    return TestResult::kFail;
  } else if (successCount > 0) {
    return TestResult::kPass;
  } else if (skipCount > 0) {
    return TestResult::kSkip;
  } else {
    return TestResult::kUnknown;
  }
}

std::string generateFailureLog(const std::string &log,
                               const std::string_view &desc,
                               const std::string_view &rationale) {

  std::stringstream failureMessage;
  failureMessage << log << std::endl;
  failureMessage << "**What the test is doing**: " << desc << std::endl;
  failureMessage << "**Why the test should be fixed**: " << rationale
                 << std::endl;

  return failureMessage.str();
}

void presentTestResult(TestResult result, const std::string &log,
                       const std::string_view &desc,
                       const std::string_view &rationale) {
  switch (result) {
  case TestResult::kPass:
    SUCCEED();
    break;
  case TestResult::kFail:
    ADD_FAILURE() << generateFailureLog(log, desc, rationale);
    break;
  case TestResult::kSkip:
    GTEST_SKIP() << log;
    break;
  case TestResult::kUnknown:
    ADD_FAILURE() << "Could not determine test result.\n" << log;
    break;
  default:
    ADD_FAILURE() << log;
    break;
  }
}
} // namespace

IgtTestHelper::IgtTestHelper(const std::string test_name)
    : test_name_("/data/igt_tests/" + test_name + "64") {
  DCHECK(test_name.length());
  auto product_name = runCommand("getprop ro.product.name");
  is_avd_ = (product_name && product_name->find("cf_") != std::string::npos);
}

// static
std::string IgtTestHelper::generateGTestName(
    const ::testing::TestParamInfo<IgtSubtestParams> &info) {
  std::string dashedName(info.param.name);

  // Sanitize the name by keeping only alphanumeric characters and the '-' separator.
  std::string sanitized;
  for (char c : dashedName) {
    if (std::isalnum(static_cast<unsigned char>(c)) || c == '-') {
      sanitized += c;
    }
  }
  dashedName = sanitized;

  // convert test-name to PascalCase
  std::stringstream ss(dashedName);
  std::string word;
  std::string pascalCaseName;
  while (std::getline(ss, word, '-')) {
    if (!word.empty()) {
      // Capitalize the first letter
      word[0] = std::toupper(word[0]);
      pascalCaseName += word;
    }
  }

  // GTest requires a non-empty alphanumeric name.
  if (pascalCaseName.empty()) {
    return "Subtest" + std::to_string(info.index);
  }

  return pascalCaseName;
}

void IgtTestHelper::runSubTest(const IgtSubtestParams &subtest) {
  CHECK(test_name_.size());
  std::optional<std::string> log =
      runCommand(test_name_ + " --run-subtest " + subtest.name, is_avd_);
  if (!log.has_value())
    return;

  TestResult result = getSubtestTestResultFromLog(log.value(), subtest.name);
  presentTestResult(result, log.value(), subtest.desc, subtest.rationale);
}

void IgtTestHelper::runTest(const std::string &desc,
                            const std::string &rationale) {
  CHECK(test_name_.size());

  std::optional<std::string> log = runCommand(test_name_, is_avd_);
  if (!log.has_value())
    return;

  TestResult result = getTestResultFromLog(log.value());
  presentTestResult(result, log.value(), desc, rationale);
}

} // namespace igt
