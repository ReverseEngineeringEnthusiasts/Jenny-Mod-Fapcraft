package com.trolmastercard.sexmod.custom;

/** One choice in a packed look ({@code GoblinLook}, {@code KoboldLook}): {@code count} values, {@code bits} wide at {@code shift}. */
public record LookField(String name, int shift, int bits, int count) {
    private int mask() {
        return (1 << this.bits) - 1;
    }

    public int get(int look) {
        return (look >> this.shift & this.mask()) % this.count;
    }

    public int turn(int look, int by) {
        return look & ~(this.mask() << this.shift) | Math.floorMod(this.get(look) + by, this.count) << this.shift;
    }
}
