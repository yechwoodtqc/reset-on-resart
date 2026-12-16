package com.lge.resetonrestart;

interface IResetPolicyService {
    void requestWipe(int flags, String source);
}
