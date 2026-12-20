package com.pki.ca.enums;

public enum CaStatus {
    INITIALIZING, PENDING_ROOT_SIGNATURE, PENDING_ACTIVATION, ACTIVE, RETIRING,
    RETIRED, SUSPENDED, COMPROMISED, DECOMMISSIONED;

    public boolean servesStatus() { return this==ACTIVE || this==RETIRING; }
}
