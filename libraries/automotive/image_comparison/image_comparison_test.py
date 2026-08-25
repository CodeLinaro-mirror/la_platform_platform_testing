# Copyright (C) 2026 The Android Open Source Project
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

import os
import tempfile
import unittest

import cv2
from image_comparison_library import image_comparison
import numpy as np


class ImageComparisonTest(unittest.TestCase):

  def setUp(self):
    super().setUp()
    self.test_dir = tempfile.TemporaryDirectory()
    self.img1_path = os.path.join(self.test_dir.name, 'img1.png')
    self.img2_path = os.path.join(self.test_dir.name, 'img2.png')
    self.diff_path = os.path.join(self.test_dir.name, 'diff.png')

  def tearDown(self):
    self.test_dir.cleanup()
    super().tearDown()

  def test_ssim_identical(self):
    img = np.zeros((100, 100, 3), dtype=np.uint8)
    cv2.rectangle(img, (20, 20), (80, 80), (255, 255, 255), -1)
    cv2.imwrite(self.img1_path, img)
    cv2.imwrite(self.img2_path, img)

    comparator = image_comparison.CompareImagesUsingSSIM(
        golden_image_path=self.img1_path,
        test_image_path=self.img2_path,
        ssim_threshold=0.95,
    )
    self.assertTrue(comparator.are_images_similar())

  def test_ssim_different(self):
    img1 = np.zeros((100, 100, 3), dtype=np.uint8)
    cv2.rectangle(img1, (20, 20), (80, 80), (255, 255, 255), -1)
    img2 = np.zeros((100, 100, 3), dtype=np.uint8)
    cv2.rectangle(img2, (40, 40), (100, 100), (255, 255, 255), -1)

    cv2.imwrite(self.img1_path, img1)
    cv2.imwrite(self.img2_path, img2)

    comparator = image_comparison.CompareImagesUsingSSIM(
        golden_image_path=self.img1_path,
        test_image_path=self.img2_path,
        ssim_threshold=0.95,
    )
    self.assertFalse(comparator.are_images_similar())

  def test_ssim_save_diff_image(self):
    img1 = np.zeros((100, 100, 3), dtype=np.uint8)
    cv2.rectangle(img1, (20, 20), (80, 80), (255, 255, 255), -1)
    img2 = np.zeros((100, 100, 3), dtype=np.uint8)
    cv2.rectangle(img2, (40, 40), (100, 100), (255, 255, 255), -1)

    cv2.imwrite(self.img1_path, img1)
    cv2.imwrite(self.img2_path, img2)

    comparator = image_comparison.CompareImagesUsingSSIM(
        golden_image_path=self.img1_path,
        test_image_path=self.img2_path,
        ssim_threshold=0.95,
    )
    self.assertFalse(comparator.are_images_similar())
    comparator.save_diff_image(self.diff_path)
    self.assertTrue(os.path.exists(self.diff_path))
    diff_img = cv2.imread(self.diff_path)
    self.assertIsNotNone(diff_img)
    self.assertEqual(diff_img.shape, (100, 100, 3))

  def test_ssim_save_diff_image_uninitialized_raises(self):
    img = np.zeros((100, 100, 3), dtype=np.uint8)
    cv2.imwrite(self.img1_path, img)
    cv2.imwrite(self.img2_path, img)

    comparator = image_comparison.CompareImagesUsingSSIM(
        golden_image_path=self.img1_path,
        test_image_path=self.img2_path,
    )
    with self.assertRaises(image_comparison.ImageComparisonError):
      comparator.save_diff_image(self.diff_path)

  def test_ssim_exclude_area(self):
    img1 = np.zeros((100, 100, 3), dtype=np.uint8)
    img2 = np.zeros((100, 100, 3), dtype=np.uint8)
    cv2.rectangle(img1, (20, 20), (40, 40), (255, 255, 255), -1)
    cv2.rectangle(img2, (20, 20), (40, 40), (0, 255, 0), -1)

    cv2.imwrite(self.img1_path, img1)
    cv2.imwrite(self.img2_path, img2)

    comparator = image_comparison.CompareImagesUsingSSIM(
        golden_image_path=self.img1_path,
        test_image_path=self.img2_path,
        exclude_area=(15, 15, 45, 45),
        ssim_threshold=0.95,
    )
    self.assertTrue(comparator.are_images_similar())

  def test_ssim_rejects_solid_image(self):
    img1 = np.zeros((100, 100, 3), dtype=np.uint8)
    cv2.rectangle(img1, (20, 20), (80, 80), (255, 255, 255), -1)
    # Solid red image
    img2 = np.full((100, 100, 3), (0, 0, 255), dtype=np.uint8)

    cv2.imwrite(self.img1_path, img1)
    cv2.imwrite(self.img2_path, img2)

    comparator = image_comparison.CompareImagesUsingSSIM(
        golden_image_path=self.img1_path,
        test_image_path=self.img2_path,
        ssim_threshold=0.95,
    )
    self.assertFalse(comparator.are_images_similar())

  def test_ssim_dimension_mismatch(self):
    img1 = np.zeros((100, 100, 3), dtype=np.uint8)
    img2 = np.zeros((120, 100, 3), dtype=np.uint8)
    cv2.imwrite(self.img1_path, img1)
    cv2.imwrite(self.img2_path, img2)

    with self.assertRaises(image_comparison.ImageComparisonError):
      image_comparison.CompareImagesUsingSSIM(
          golden_image_path=self.img1_path,
          test_image_path=self.img2_path,
      )

  def test_ssim_undersized_image(self):
    img1 = np.zeros((10, 10, 3), dtype=np.uint8)
    img2 = np.zeros((10, 10, 3), dtype=np.uint8)
    cv2.imwrite(self.img1_path, img1)
    cv2.imwrite(self.img2_path, img2)

    with self.assertRaises(image_comparison.ImageComparisonError):
      image_comparison.CompareImagesUsingSSIM(
          golden_image_path=self.img1_path,
          test_image_path=self.img2_path,
      )

  def test_ssim_missing_image(self):
    with self.assertRaises(image_comparison.ImageComparisonError):
      image_comparison.CompareImagesUsingSSIM(
          golden_image_path='/nonexistent/golden.png',
          test_image_path='/nonexistent/test.png',
      )


if __name__ == '__main__':
  unittest.main()
