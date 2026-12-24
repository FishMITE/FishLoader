// Map pixel centers using the actual extents, including odd-sized windows.
// In particular the two directions must agree on ties at an even reduction.
ivec2 mapPixel(ivec2 p, ivec2 fromSize, ivec2 toSize) {
    if (all(equal(fromSize, toSize))) return p;
    return ((2 * p + 1) * toSize) / (2 * fromSize);
}

// Integer partitions are one or two pixels wide for scales >= 0.5.
// Phase zero preserves the center lattice during motion. Visit the four
// corners in Gray code order so only one axis changes at a time.
ivec2 receiverAt(ivec2 q, ivec2 low, ivec2 size, int phase) {
    if (phase == 0) return mapPixel(q, low, size);
    int i = phase - 1;
    ivec2 corner = ivec2((i ^ (i >> 1)) & 1, i >> 1);
    return ((q + corner) * size) / low - corner;
}

ivec2 lightingCell(ivec2 p, ivec2 size, ivec2 low, int phase) {
    if (phase == 0) return mapPixel(p, size, low);
    return ((p + 1) * low - 1) / size;
}
