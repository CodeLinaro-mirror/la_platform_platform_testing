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

import abc
import logging
from typing import Optional, Tuple

import cv2
import numpy as np
from PIL import Image
from PIL import ImageChops
from PIL import ImageDraw


_LOG_TAG = 'ImageComparison'


class ImageComparisonError(Exception):
  """Base exception for image comparison errors."""

  pass


class ImageComparator(abc.ABC):
  """Abstract base class for image comparison strategies."""

  def __init__(
      self,
      golden_image_path: str,
      test_image_path: str,
      exclude_area: Optional[Tuple[int, int, int, int]] = None,
      include_area: Optional[Tuple[int, int, int, int]] = None,
  ):
    self._golden_image_path = golden_image_path
    self._test_image_path = test_image_path
    self._diff_image = None
    self._exclude_area = exclude_area
    self._include_area = include_area

  @abc.abstractmethod
  def are_images_similar(self) -> bool:
    """Compares the two images and determines if they are similar.

    Returns:
        True if the images are considered similar, False otherwise.
    """
    raise NotImplementedError

  @abc.abstractmethod
  def save_diff_image(self, diff_image_path: str) -> None:
    """Saves a visual representation of the difference between the images.

    Args:
        diff_image_path: The path where the difference image will be saved.
    """
    raise NotImplementedError

  def _create_exclusion_mask(self, image_size):
    """Create a black mask to be used to exclude an area of both images.

    Args:
        image_size: The golden image to apply the exclusion mask.

    Returns:
        PIL mask where exclude_area are black(0) and included are white(255)
    """
    logging.info(f'{_LOG_TAG}: Creating exclusion mask')
    mask = Image.new('L', image_size, 255)
    mask_drawer = ImageDraw.Draw(mask)
    if self._exclude_area:
      mask_drawer.rectangle(self._exclude_area, fill=0)
    if self._include_area:
      image_right, image_bottom = image_size
      include_left, include_top, include_right, include_bottom = (
          self._include_area
      )
      mask_drawer.rectangle((0, 0, image_right, include_top), fill=0)
      mask_drawer.rectangle(
          (0, include_bottom, image_right, image_bottom), fill=0
      )
      mask_drawer.rectangle(
          (0, include_top, include_left, include_bottom), fill=0
      )
      mask_drawer.rectangle(
          (include_right, include_top, image_right, include_bottom), fill=0
      )
    return mask

  @abc.abstractmethod
  def apply_exclusion_mask(self, mask: Image):
    """Applies the given mask to golden and to create final images for testing.

    Args:
        mask: The path where the difference image will be saved.
    """
    raise NotImplementedError


class CompareImagesUsingMSE(ImageComparator):
  """Compares two images using mean squared error (MSE).

  This method is effective for detecting pixel-level differences and is
  robust against minor variations that might not be perceptible to the human
  eye. It is particularly useful when comparing images that should be nearly
  identical.
  """

  _DEFAULT_DIFF_THRESHOLD = 1.0

  def __init__(
      self,
      golden_image_path: str,
      test_image_path: str,
      diff_threshold: float = _DEFAULT_DIFF_THRESHOLD,
      exclude_area: Optional[Tuple[int, int, int, int]] = None,
      include_area: Optional[Tuple[int, int, int, int]] = None,
  ):
    super().__init__(
        golden_image_path, test_image_path, exclude_area, include_area
    )
    self.diff_threshold = diff_threshold
    self._load_and_process_images()

  def _load_and_process_images(self):
    """Loads images, validates them, and calculates the difference."""
    try:
      logging.info(
          f'{_LOG_TAG}: Loading golden image: {self._golden_image_path}'
      )
      golden_image = cv2.imread(self._golden_image_path)
      if golden_image is None:
        raise ImageComparisonError(
            f'Failed to load golden image at: {self._golden_image_path}'
        )

      logging.info(f'{_LOG_TAG}: Loading test image: {self._test_image_path}')
      test_image = cv2.imread(self._test_image_path)
      if test_image is None:
        raise ImageComparisonError(
            f'Failed to load test image at: {self._test_image_path}'
        )

      if golden_image.shape != test_image.shape:
        raise ImageComparisonError(
            'Images have different dimensions: '
            f'Golden={golden_image.shape}, Test={test_image.shape}'
        )

      self._golden_image = cv2.cvtColor(golden_image, cv2.COLOR_BGR2RGB)
      self._test_image = cv2.cvtColor(test_image, cv2.COLOR_BGR2RGB)

      # Check if test image is solid color (common failure mode)
      # Using np.unique is efficient for numpy arrays.
      self._is_test_image_solid = len(np.unique(self._test_image)) <= 1

      image_size = (self._golden_image.shape[1], self._golden_image.shape[0])

      # apply the exclusion mask
      if self._exclude_area or self._include_area:
        mask = self._create_exclusion_mask(image_size)
        self.apply_exclusion_mask(mask)

      self._diff_image = cv2.absdiff(self._golden_image, self._test_image)

    except Exception as e:
      raise ImageComparisonError(
          'Error processing images for MSE comparison.'
      ) from e

  def apply_exclusion_mask(self, mask: Image):
    """Applies a black mask to the excluded area on both images."""
    logging.info(
        f'{_LOG_TAG}: Applying exclusion mask to area: {self._exclude_area}'
    )
    # Convert PIL mask to a Numpy array
    mask_np = np.array(mask)
    # Apply the mask. OpenCV's bitwise_and requires two input arrays.
    # We AND the image with itself to keep the original pixels where
    # the mask is non-zero, and set them to zero elsewhere.
    self._golden_image = cv2.bitwise_and(
        self._golden_image, self._golden_image, mask=mask_np
    )
    self._test_image = cv2.bitwise_and(
        self._test_image, self._test_image, mask=mask_np
    )

  def are_images_similar(self) -> bool:
    if getattr(self, '_is_test_image_solid', False):
      logging.info(
          f'{_LOG_TAG}: Test image is a solid color. Failing comparison.'
      )
      return False

    height, width, _ = self._golden_image.shape
    diff_float = self._diff_image.astype(float)
    error_margin = np.sum(diff_float**2)
    mse = error_margin / (height * width)
    logging.info(
        f'{_LOG_TAG}: MSE value: {mse:.2f} (Threshold:'
        f' {self.diff_threshold:.2f})'
    )
    return mse <= self.diff_threshold

  def save_diff_image(self, diff_image_path: str) -> None:
    logging.info(f'{_LOG_TAG}: Saving diff image to {diff_image_path}')
    # Convert back to BGR for saving with OpenCV
    diff_bgr = cv2.cvtColor(self._diff_image, cv2.COLOR_RGB2BGR)
    cv2.imwrite(diff_image_path, diff_bgr)


class CompareImagesUsingPIL(ImageComparator):
  """Compares two images using the Python Imaging Library (PIL).

  This method is useful for structural comparisons and can optionally
  exclude regions from the comparison, which is ideal for ignoring dynamic
  elements like clocks or status bars.
  """

  def __init__(
      self,
      golden_image_path: str,
      test_image_path: str,
      exclude_area: Optional[Tuple[int, int, int, int]] = None,
      include_area: Optional[Tuple[int, int, int, int]] = None,
  ):
    super().__init__(
        golden_image_path, test_image_path, exclude_area, include_area
    )
    self._load_and_process_images()

  def _load_and_process_images(self):
    """Loads images, validates them, and calculates the difference."""
    try:
      logging.info(
          f'{_LOG_TAG}: Loading golden image: {self._golden_image_path}'
      )
      golden_image = Image.open(self._golden_image_path).convert('RGB')

      logging.info(f'{_LOG_TAG}: Loading test image: {self._test_image_path}')
      test_image = Image.open(self._test_image_path).convert('RGB')

      if golden_image.size != test_image.size:
        raise ImageComparisonError(
            'Images have different sizes: '
            f'Golden={golden_image.size}, Test={test_image.size}'
        )

      self._golden_image = golden_image
      self._test_image = test_image

      self._is_test_image_solid = bool(self._test_image.getcolors(1))

      if self._exclude_area or self._include_area:
        mask = self._create_exclusion_mask(self._golden_image.size)
        self.apply_exclusion_mask(mask)

      self._diff_image = ImageChops.difference(
          self._golden_image, self._test_image
      )
    except FileNotFoundError as e:
      raise ImageComparisonError(f'Image file not found: {e.filename}') from e
    except Exception as e:
      raise ImageComparisonError(
          'Error processing images for PIL comparison.'
      ) from e

  def apply_exclusion_mask(self, mask: Image):
    """Applies a black mask to the excluded area on both images."""
    logging.info(
        f'{_LOG_TAG}: Applying exclusion mask to area: {self._exclude_area}'
    )
    black_img = Image.new('RGB', self._golden_image.size, (0, 0, 0))

    self._golden_image = ImageChops.composite(
        self._golden_image, black_img, mask
    )
    self._test_image = ImageChops.composite(self._test_image, black_img, mask)

  def are_images_similar(self) -> bool:
    if not self._diff_image:
      return False

    if getattr(self, '_is_test_image_solid', False):
      logging.info(
          f'{_LOG_TAG}: Test image is a solid color. Failing comparison.'
      )
      return False

    diff_bbox = self._diff_image.getbbox()
    if diff_bbox:
      logging.info(
          f'{_LOG_TAG}: Images are not similar. Difference bounding box:'
          f' {diff_bbox}'
      )
      return False

    logging.info(f'{_LOG_TAG}: Images are similar.')
    return True

  def save_diff_image(self, diff_image_path: str) -> None:
    logging.info(f'{_LOG_TAG}: Saving diff image to {diff_image_path}')
    self._diff_image.save(diff_image_path)

    # Highlight the difference image in violet color (138,43,226)
    # Convert the difference image to grayscale for thresholding
    diff_gray = self._diff_image.convert('L')
    # Create a binary mask where differences are white and
    # no differences are black
    mask = diff_gray.point(lambda p: 255 if p > 0 else 0)
    highlight_color = Image.new('RGB', self._golden_image.size, (138, 43, 226))
    highlighted_diff_image = Image.composite(
        highlight_color, self._golden_image, mask
    )

    # Save the highlighted difference image
    diff_image_path_parts = diff_image_path.rsplit('.', 1)
    highlighted_diff_image_path = (
        f'{diff_image_path_parts[0]}_highlighted.{diff_image_path_parts[1]}'
    )
    logging.info(
        f'{_LOG_TAG}: Saving highlighted diff image to'
        f' {highlighted_diff_image_path}'
    )
    highlighted_diff_image.save(highlighted_diff_image_path)


class CompareImagesUsingTemplateMatching(ImageComparator):
  """Compares images by verifying if a template is present within a target."""

  _DEFAULT_MATCH_THRESHOLD = 0.95

  def __init__(
      self,
      golden_image_path: str,
      test_image_path: str,
      match_threshold: float = _DEFAULT_MATCH_THRESHOLD,
      exclude_area: Optional[Tuple[int, int, int, int]] = None,
      include_area: Optional[Tuple[int, int, int, int]] = None,
  ):
    super().__init__(
        golden_image_path, test_image_path, exclude_area, include_area
    )
    self.match_threshold = match_threshold
    self._load_and_process_images()

  def _load_and_process_images(self):
    """Loads images and prepares them for template matching."""
    try:
      logging.info(
          f'{_LOG_TAG}: Loading template image (golden):'
          f' {self._golden_image_path}'
      )
      golden_image = cv2.imread(self._golden_image_path)
      if golden_image is None:
        raise ImageComparisonError(
            f'Failed to load golden image at: {self._golden_image_path}'
        )

      logging.info(
          f'{_LOG_TAG}: Loading main image (test): {self._test_image_path}'
      )
      test_image = cv2.imread(self._test_image_path)
      if test_image is None:
        raise ImageComparisonError(
            f'Failed to load test image at: {self._test_image_path}'
        )

      self._golden_image = cv2.cvtColor(golden_image, cv2.COLOR_BGR2RGB)
      self._test_image = cv2.cvtColor(test_image, cv2.COLOR_BGR2RGB)

      # In template matching, golden must be smaller than or equal to test
      if (
          self._golden_image.shape[0] > self._test_image.shape[0]
          or self._golden_image.shape[1] > self._test_image.shape[1]
      ):
        raise ImageComparisonError(
            'Template image (golden) dimensions'
            f' {self._golden_image.shape} are larger than main image (test)'
            f' dimensions {self._test_image.shape}'
        )

      self._is_test_image_solid = len(np.unique(self._test_image)) <= 1
      self._match_loc = (0, 0)
      self._match_val = 0.0

    except Exception as e:
      raise ImageComparisonError(
          'Error processing images for template matching.'
      ) from e

  def apply_exclusion_mask(self, mask: Image):
    # Not supported for template matching
    pass

  def are_images_similar(self) -> bool:
    if getattr(self, '_is_test_image_solid', False):
      logging.info(
          f'{_LOG_TAG}: Test image is a solid color. Failing comparison.'
      )
      return False

    # Apply template matching using normalized cross-correlation
    res = cv2.matchTemplate(
        self._test_image, self._golden_image, cv2.TM_CCOEFF_NORMED
    )
    _, max_val, _, max_loc = cv2.minMaxLoc(res)

    logging.info(
        f'{_LOG_TAG}: Template matching max value: {max_val:.4f} at'
        f' {max_loc} (Threshold: {self.match_threshold:.4f})'
    )

    self._match_loc = max_loc
    self._match_val = max_val

    return max_val >= self.match_threshold

  def save_diff_image(self, diff_image_path: str) -> None:
    logging.info(
        f'{_LOG_TAG}: Saving template match visualization to {diff_image_path}'
    )
    h, w, _ = self._golden_image.shape
    test_image_copy = self._test_image.copy()

    # Draw a bounding box around the matched area on the test image
    top_left = self._match_loc
    bottom_right = (top_left[0] + w, top_left[1] + h)

    # Draw a red rectangle (R=255, G=0, B=0) with thickness 3
    cv2.rectangle(test_image_copy, top_left, bottom_right, (255, 0, 0), 3)

    # Convert to BGR for saving
    diff_bgr = cv2.cvtColor(test_image_copy, cv2.COLOR_RGB2BGR)
    cv2.imwrite(diff_image_path, diff_bgr)


class CompareImagesUsingSSIM(ImageComparator):
  """Compares two images using Structural Similarity Index Measure (SSIM).

  Based on Wang et al. (2004), "Image Quality Assessment: From Error
  Visibility to Structural Similarity", IEEE Transactions on Image Processing.
  Calculates local SSIM across channels using Gaussian window weighting.
  """

  _DEFAULT_SSIM_THRESHOLD = 0.95

  # Wang et al. (2004) stability constants for 8-bit dynamic range (L=255.0).
  # K1 << 1 is the luminance comparison stability factor (Section III-B).
  _K1 = 0.01
  # K2 << 1 is contrast/structure comparison stability factor (Section III-B).
  _K2 = 0.03
  # Dynamic range of pixel values (255.0 for standard 8-bit image depth).
  _L = 255.0
  # C1 = (K1 * L)^2 = (0.01 * 255)^2 = 6.5025: prevents division by zero when
  # local mean luminance is near zero (dark regions).
  _C1 = (_K1 * _L) ** 2
  # C2 = (K2 * L)^2 = (0.03 * 255)^2 = 58.5225: prevents division by zero in
  # uniform or low-variance regions.
  _C2 = (_K2 * _L) ** 2

  # 11x11 symmetric Gaussian weighting window specified by Wang et al. (2004)
  # to model the human visual system's spatial frequency sensitivity.
  _GAUSSIAN_KERNEL_SIZE = 11
  # Standard deviation sigma=1.5 for the Gaussian weighting window.
  _GAUSSIAN_SIGMA = 1.5
  # Margin radius = (11 - 1) // 2 = 5 pixels; cropped from edges to avoid
  # artificial boundary padding artifacts from 2D convolution.
  _BORDER_MARGIN = (_GAUSSIAN_KERNEL_SIZE - 1) // 2

  def __init__(
      self,
      golden_image_path: str,
      test_image_path: str,
      ssim_threshold: float = _DEFAULT_SSIM_THRESHOLD,
      exclude_area: Optional[Tuple[int, int, int, int]] = None,
      include_area: Optional[Tuple[int, int, int, int]] = None,
  ):
    super().__init__(
        golden_image_path, test_image_path, exclude_area, include_area
    )
    self.ssim_threshold = ssim_threshold
    self._ssim_value = 0.0
    self._diff_map = None
    self._load_and_process_images()

  def _load_and_process_images(self) -> None:
    try:
      logging.info(
          '%s: Loading golden image: %s', _LOG_TAG, self._golden_image_path
      )
      golden_image = cv2.imread(self._golden_image_path)
      logging.info(
          '%s: Loading test image: %s', _LOG_TAG, self._test_image_path
      )
      test_image = cv2.imread(self._test_image_path)

      if golden_image is None or test_image is None:
        raise ImageComparisonError('Failed to load one or both images.')

      if golden_image.shape != test_image.shape:
        raise ImageComparisonError(
            'Images have different sizes: '
            f'Golden={golden_image.shape}, Test={test_image.shape}'
        )

      h, w = golden_image.shape[:2]
      # Ensure image dimensions are larger than border margins (10px total).
      if h <= self._BORDER_MARGIN * 2 or w <= self._BORDER_MARGIN * 2:
        raise ImageComparisonError(
            f'Image dimensions ({w}x{h}) must be greater than kernel margin '
            f'({self._BORDER_MARGIN * 2}x{self._BORDER_MARGIN * 2})'
        )

      # Convert BGR (OpenCV default) to RGB.
      self._golden_image = cv2.cvtColor(golden_image, cv2.COLOR_BGR2RGB)
      self._test_image = cv2.cvtColor(test_image, cv2.COLOR_BGR2RGB)

      # Check if raw test image is solid before applying any exclusion mask.
      self._is_test_image_solid = bool(
          (self._test_image == self._test_image[0, 0]).all()
      )

      # Apply exclusion or inclusion area masks if specified.
      if self._exclude_area or self._include_area:
        mask = self._create_exclusion_mask((w, h))
        self.apply_exclusion_mask(mask)

    except ImageComparisonError:
      raise
    except Exception as e:
      raise ImageComparisonError(
          'Error processing images for SSIM comparison.'
      ) from e

  def apply_exclusion_mask(self, mask: Image) -> None:
    """Applies binary mask (0 = excluded, 255 = included) to both images."""
    mask_np = np.array(mask)
    self._golden_image[mask_np == 0] = 0
    self._test_image[mask_np == 0] = 0

  def _calculate_ssim(
      self, img1: np.ndarray, img2: np.ndarray
  ) -> Tuple[float, np.ndarray]:
    """Calculates mean SSIM index and local SSIM map (Wang et al., 2004)."""
    img1 = img1.astype(np.float64)
    img2 = img2.astype(np.float64)

    # Construct 11x11 normalized 2D Gaussian weighting window with sigma=1.5.
    kernel = cv2.getGaussianKernel(
        self._GAUSSIAN_KERNEL_SIZE, self._GAUSSIAN_SIGMA
    )
    window = np.outer(kernel, kernel.transpose())

    m = self._BORDER_MARGIN
    # Local Gaussian means mu_x = E[X], mu_y = E[Y], cropping outer 5px border.
    mu1 = cv2.filter2D(img1, -1, window)[m:-m, m:-m]
    mu2 = cv2.filter2D(img2, -1, window)[m:-m, m:-m]
    mu1_sq = mu1**2
    mu2_sq = mu2**2
    mu1_mu2 = mu1 * mu2

    # Local variances sigma_x^2 = E[X^2] - mu_x^2, sigma_y^2 = E[Y^2] - mu_y^2.
    # np.maximum(0, ...) clamps floating-point errors yielding negative values.
    sigma1_sq = np.maximum(
        0, cv2.filter2D(img1**2, -1, window)[m:-m, m:-m] - mu1_sq
    )
    sigma2_sq = np.maximum(
        0, cv2.filter2D(img2**2, -1, window)[m:-m, m:-m] - mu2_sq
    )
    # Local covariance sigma_xy = E[XY] - mu_x * mu_y.
    sigma12 = cv2.filter2D(img1 * img2, -1, window)[m:-m, m:-m] - mu1_mu2

    # Unified SSIM index formula (Wang et al., 2004 Eq. 13):
    # SSIM = [(2*mu1*mu2 + C1)(2*sigma12 + C2)] /
    #        [(mu1^2 + mu2^2 + C1)(sigma1^2 + sigma2^2 + C2)]
    ssim_map = (
        (2 * mu1_mu2 + self._C1) * (2 * sigma12 + self._C2)
    ) / (
        (mu1_sq + mu2_sq + self._C1) * (sigma1_sq + sigma2_sq + self._C2)
    )
    # Return mean SSIM score across pixels and channels, and the SSIM map.
    return float(ssim_map.mean()), ssim_map

  def are_images_similar(self) -> bool:
    if getattr(self, '_is_test_image_solid', False):
      logging.info(
          '%s: Test image is solid color. Failing comparison.', _LOG_TAG
      )
      return False

    self._ssim_value, self._diff_map = self._calculate_ssim(
        self._golden_image, self._test_image
    )
    logging.info(
        '%s: SSIM score: %.4f (Threshold: %s)',
        _LOG_TAG,
        self._ssim_value,
        self.ssim_threshold,
    )

    return self._ssim_value >= self.ssim_threshold

  def save_diff_image(self, diff_image_path: str) -> None:
    if self._diff_map is None:
      raise ImageComparisonError(
          'Cannot save diff image: diff map has not been generated.'
      )

    logging.info('%s: Saving SSIM diff map to %s', _LOG_TAG, diff_image_path)
    # Mean across channels (if 3-channel) to obtain single intensity diff map.
    diff_map_vis = (
        self._diff_map.mean(axis=2)
        if len(self._diff_map.shape) == 3
        else self._diff_map
    )
    # Invert SSIM (1.0 = identical -> 0 diff, -1.0..0.0 = high diff -> 255).
    # np.clip(..., 0, 255) ensures negative SSIM values do not overflow uint8.
    diff_vis = np.clip(255 * (1.0 - diff_map_vis), 0, 255).astype(np.uint8)
    # Pad 5px border back so saved diff image matches input dimensions.
    diff_vis = np.pad(
        diff_vis,
        pad_width=self._BORDER_MARGIN,
        mode='constant',
        constant_values=0,
    )
    # Map grayscale diff to JET colormap (blue = same, red = large diff).
    diff_color = cv2.applyColorMap(diff_vis, cv2.COLORMAP_JET)
    cv2.imwrite(diff_image_path, diff_color)
