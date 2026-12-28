package org.figuramc.fsb2.api.utils;

import java.util.Objects;

public final class Triple<A, B, C> {
    public final A a;
    public final B b;
    public final C c;

    public Triple(A a, B b, C c) {
        this.a = a;
        this.b = b;
        this.c = c;
    }

    public <A2> Triple<A2, B, C> withA(A2 newA) {
        return new Triple<>(newA, b, c);
    }

    public <B2> Triple<A, B2, C> withB(B2 newB) {
        return new Triple<>(a, newB, c);
    }

    public <C2> Triple<A, B, C2> withC(C2 newC) {
        return new Triple<>(a, b, newC);
    }

    @Override
    public String toString() {
        return "{" + a + ", " + b + ", " + c + "}";
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;
        Triple<?, ?, ?> triple = (Triple<?, ?, ?>) o;
        return Objects.equals(a, triple.a) && Objects.equals(b, triple.b) && Objects.equals(c, triple.c);
    }

    @Override
    public int hashCode() {
        return Objects.hash(a, b, c);
    }
}
