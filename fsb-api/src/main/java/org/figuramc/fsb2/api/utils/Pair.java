package org.figuramc.fsb2.api.utils;

import java.util.Objects;

public final class Pair<A, B> {
    public final A a;
    public final B b;

    public Pair(A a, B b) {
        this.a = a;
        this.b = b;
    }

    public <A2> Pair<A2, B> withA(A2 newA) {
        return new Pair<>(newA, b);
    }

    public <B2> Pair<A, B2> withB(B2 newB) {
        return new Pair<>(a, newB);
    }

    @Override
    public String toString() {
        return "{" + a + ", " + b + "}";
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;
        Pair<?, ?> pair = (Pair<?, ?>) o;
        return Objects.equals(a, pair.a) && Objects.equals(b, pair.b);
    }

    @Override
    public int hashCode() {
        return Objects.hash(a, b);
    }
}
