package dev.h3.steering;

final class Timing {
  enum Result {
    WAIT,
    READY,
    STOP
  }

  static Result check(long start, long sample, long now) {
    if (now < start || now - start > 5500 || sample > now || now - sample > 1250)
      return Result.STOP;
    return sample <= start || now - sample > 650 ? Result.WAIT : Result.READY;
  }
}
