// One exactly representable R32F integer per tile. Column zero belongs to the exposure meter.
const int shaftTile = 8;
const int shaftSteps = 24;
const float shaftStep = .75;
const float shaftRange = shaftStep * float(shaftSteps);
const float shaftFadeEnd = 24.0;
