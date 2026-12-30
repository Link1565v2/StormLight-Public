// How far each fingertip of a bare hand is from its thumb, in the OpenXR session of Meta's SDK.
//
// The SDK (0.15.0) gives a hand's pinches as buttons, but not all of them: the index finger is A or X, the
// ring finger B or Y and the little finger the grip. A middle-finger pinch it leaves out. It has the hand
// tracking extensions switched on, though, and hands out its session, so this asks the headset itself.
//
// Everything here runs on the thread of the SDK's systems, the app's main one.

#include <jni.h>
#include <android/log.h>
#include <openxr/openxr.h>

#include <cmath>
#include <ctime>

#define LOG(...) __android_log_print(ANDROID_LOG_INFO, "StormLightHands", __VA_ARGS__)

namespace {

struct {
  XrSession session = XR_NULL_HANDLE;
  XrSpace space = XR_NULL_HANDLE;
  XrSpace head = XR_NULL_HANDLE;
  XrHandTrackerEXT trackers[2] = {};
  PFN_xrLocateHandJointsEXT locate = nullptr;
  PFN_xrLocateSpace place = nullptr;
  XrResult told = XR_SUCCESS;
  // It has said at least once that it really sees a hand, so that its not saying so means something.
  bool tracks = false;
} hands;

int64_t now() {
  // The Quest's OpenXR time is Android's own monotonic clock.
  timespec t{};
  clock_gettime(CLOCK_MONOTONIC, &t);
  return t.tv_sec * 1000000000LL + t.tv_nsec;
}

template <typename F>
F function(PFN_xrGetInstanceProcAddr find, XrInstance instance, const char* name) {
  PFN_xrVoidFunction found = nullptr;
  if (XR_FAILED(find(instance, name, &found))) LOG("No %s", name);
  return reinterpret_cast<F>(found);
}

// Makes a tracker of our own for each hand, once for each session. What belonged to an earlier session went with it.
void begin(XrInstance instance, XrSession session, PFN_xrGetInstanceProcAddr find) {
  hands = {};
  hands.session = session;
  auto makeSpace = function<PFN_xrCreateReferenceSpace>(find, instance, "xrCreateReferenceSpace");
  auto makeTracker = function<PFN_xrCreateHandTrackerEXT>(find, instance, "xrCreateHandTrackerEXT");
  hands.locate = function<PFN_xrLocateHandJointsEXT>(find, instance, "xrLocateHandJointsEXT");
  if (!makeSpace || !makeTracker || !hands.locate) return;
  XrReferenceSpaceCreateInfo space{XR_TYPE_REFERENCE_SPACE_CREATE_INFO};
  space.referenceSpaceType = XR_REFERENCE_SPACE_TYPE_LOCAL;
  space.poseInReferenceSpace.orientation.w = 1;
  XrResult result = makeSpace(session, &space, &hands.space);
  LOG("Space: %d", result);
  if (XR_FAILED(result)) {
    hands.space = XR_NULL_HANDLE;
    return;
  }
  // (Without the head, only the rep counter is missing.)
  hands.place = function<PFN_xrLocateSpace>(find, instance, "xrLocateSpace");
  space.referenceSpaceType = XR_REFERENCE_SPACE_TYPE_VIEW;
  result = makeSpace(session, &space, &hands.head);
  if (XR_FAILED(result)) {
    LOG("Head: %d", result);
    hands.head = XR_NULL_HANDLE;
  }
  for (int h = 0; h < 2; h++) {
    XrHandTrackerCreateInfoEXT info{XR_TYPE_HAND_TRACKER_CREATE_INFO_EXT};
    info.hand = h == 0 ? XR_HAND_LEFT_EXT : XR_HAND_RIGHT_EXT;
    info.handJointSet = XR_HAND_JOINT_SET_DEFAULT_EXT;
    result = makeTracker(session, &info, &hands.trackers[h]);
    if (XR_FAILED(result)) hands.trackers[h] = XR_NULL_HANDLE;
    LOG("Hand tracker %d: %d", h, result);
  }
}

}  // namespace

// Fills [out] with the distances of the index, middle, ring and little fingertips from the thumb's, in metres,
// and what the headset itself says of the hand (XrHandTrackingAimFlagsFB, and 0x10000 for one it only guesses). [jointsOut] gets every joint's place and
// radius, and [headOut] the head's place, whether that is known, the way it looks and its top. False while the hand can't be seen.
extern "C" JNIEXPORT jboolean JNICALL Java_app_stormlight_quest_HandReader_read(
    JNIEnv* env, jobject, jlong instance, jlong session, jlong find, jint hand, jfloatArray out, jfloatArray jointsOut,
    jfloatArray headOut) {
  if (!instance || !session || !find || hand < 0 || hand > 1) return false;
  auto xrSession = reinterpret_cast<XrSession>(session);
  if (xrSession != hands.session)
    begin(reinterpret_cast<XrInstance>(instance), xrSession, reinterpret_cast<PFN_xrGetInstanceProcAddr>(find));
  if (!hands.locate || hands.space == XR_NULL_HANDLE || hands.trackers[hand] == XR_NULL_HANDLE) return false;
  XrHandJointLocationEXT joints[XR_HAND_JOINT_COUNT_EXT] = {};
  XrHandTrackingAimStateFB aim{XR_TYPE_HAND_TRACKING_AIM_STATE_FB};
  XrHandJointLocationsEXT all{XR_TYPE_HAND_JOINT_LOCATIONS_EXT};
  all.next = &aim;
  all.jointCount = XR_HAND_JOINT_COUNT_EXT;
  all.jointLocations = joints;
  XrHandJointsLocateInfoEXT info{XR_TYPE_HAND_JOINTS_LOCATE_INFO_EXT};
  info.baseSpace = hands.space;
  info.time = now();
  XrResult result = hands.locate(hands.trackers[hand], &info, &all);
  if (result != hands.told) LOG("Finding joints: %d", result);
  hands.told = result;
  if (XR_FAILED(result) || !all.isActive) return false;
  const int tips[] = {XR_HAND_JOINT_INDEX_TIP_EXT, XR_HAND_JOINT_MIDDLE_TIP_EXT, XR_HAND_JOINT_RING_TIP_EXT,
                      XR_HAND_JOINT_LITTLE_TIP_EXT};
  const XrHandJointLocationEXT& thumb = joints[XR_HAND_JOINT_THUMB_TIP_EXT];
  if (!(thumb.locationFlags & XR_SPACE_LOCATION_POSITION_VALID_BIT)) return false;
  jfloat values[5];
  for (int i = 0; i < 4; i++) {
    const XrHandJointLocationEXT& tip = joints[tips[i]];
    if (!(tip.locationFlags & XR_SPACE_LOCATION_POSITION_VALID_BIT)) return false;
    const float x = tip.pose.position.x - thumb.pose.position.x, y = tip.pose.position.y - thumb.pose.position.y,
                z = tip.pose.position.z - thumb.pose.position.z;
    values[i] = std::sqrt(x * x + y * y + z * z);
  }
  // Out of its cameras' sight the headset goes on with a guess, whose places are valid but not tracked.
  const XrSpaceLocationFlags tracked = thumb.locationFlags & joints[XR_HAND_JOINT_MIDDLE_TIP_EXT].locationFlags &
                                       joints[XR_HAND_JOINT_PALM_EXT].locationFlags & XR_SPACE_LOCATION_POSITION_TRACKED_BIT;
  if (tracked) hands.tracks = true;
  values[4] = static_cast<float>((aim.status & 0xffff) | (hands.tracks && !tracked ? 0x10000 : 0));
  env->SetFloatArrayRegion(out, 0, 5, values);
  jfloat places[XR_HAND_JOINT_COUNT_EXT * 4];
  for (int j = 0; j < XR_HAND_JOINT_COUNT_EXT; j++) {
    places[j * 4] = joints[j].pose.position.x;
    places[j * 4 + 1] = joints[j].pose.position.y;
    places[j * 4 + 2] = joints[j].pose.position.z;
    places[j * 4 + 3] = joints[j].radius;
  }
  env->SetFloatArrayRegion(jointsOut, 0, XR_HAND_JOINT_COUNT_EXT * 4, places);
  jfloat head[10] = {};
  XrSpaceLocation where{XR_TYPE_SPACE_LOCATION};
  if (hands.place && hands.head != XR_NULL_HANDLE &&
      XR_SUCCEEDED(hands.place(hands.head, hands.space, info.time, &where)) &&
      (where.locationFlags & XR_SPACE_LOCATION_POSITION_VALID_BIT)) {
    head[0] = where.pose.position.x;
    head[1] = where.pose.position.y;
    head[2] = where.pose.position.z;
    head[3] = 1;
    const XrQuaternionf& q = where.pose.orientation;
    if (where.locationFlags & XR_SPACE_LOCATION_ORIENTATION_VALID_BIT) {
      head[4] = -2 * (q.x * q.z + q.w * q.y);
      head[5] = -2 * (q.y * q.z - q.w * q.x);
      head[6] = -(1 - 2 * (q.x * q.x + q.y * q.y));
      head[7] = 2 * (q.x * q.y - q.w * q.z);
      head[8] = 1 - 2 * (q.x * q.x + q.z * q.z);
      head[9] = 2 * (q.y * q.z + q.w * q.x);
    }
  }
  env->SetFloatArrayRegion(headOut, 0, 10, head);
  return true;
}
