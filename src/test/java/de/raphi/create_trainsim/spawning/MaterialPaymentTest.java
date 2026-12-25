package de.raphi.create_trainsim.spawning;

import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public class MaterialPaymentTest {
    @Test
    public void distributesLargeBillAcrossStacksWithoutChangingAvailableAmounts() {
        int[] available = { 64, 64, 64, 64, 64 };
        var plan = MaterialPayment.plan(available, new int[5],
            List.of(new MaterialPayment.Requirement(300, false, slot -> true)));
        assertNotNull(plan);
        assertArrayEquals(new int[] { 0, 0, 0, 0, 20 }, plan.counts());
        assertArrayEquals(new int[] { 64, 64, 64, 64, 64 }, available);
    }

    @Test
    public void missingLaterMaterialDoesNotPartiallyPay() {
        int[] available = { 64, 5 };
        var plan = MaterialPayment.plan(available, new int[2], List.of(
            new MaterialPayment.Requirement(32, false, slot -> slot == 0),
            new MaterialPayment.Requirement(6, false, slot -> slot == 1)));
        assertNull(plan);
        assertArrayEquals(new int[] { 64, 5 }, available);
    }

    @Test
    public void respectsStrictMatchesBeforeGenericRequirements() {
        var plan = MaterialPayment.plan(new int[] { 1, 1 }, new int[2], List.of(
            new MaterialPayment.Requirement(1, false, slot -> slot == 0),
            new MaterialPayment.Requirement(1, false, slot -> true)));
        assertNotNull(plan);
        assertArrayEquals(new int[] { 0, 0 }, plan.counts());
    }

    @Test
    public void breaksExhaustedToolAndRejectsReusingIt() {
        var damage = new MaterialPayment.Requirement(5, true, slot -> true);
        var plan = MaterialPayment.plan(new int[] { 1, 1 }, new int[] { 3, 10 }, List.of(damage));
        assertNotNull(plan);
        assertArrayEquals(new int[] { 0, 1 }, plan.counts());
        assertArrayEquals(new int[] { 3, 2 }, plan.damage());
        assertNull(MaterialPayment.plan(new int[] { 1 }, new int[] { 3 }, List.of(
            new MaterialPayment.Requirement(3, true, slot -> true),
            new MaterialPayment.Requirement(1, false, slot -> true))));
    }
}
