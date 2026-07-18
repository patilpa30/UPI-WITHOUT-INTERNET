package com.example.upi_offline.service;

import com.example.upi_offline.model.MeshPacket;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class VirtualDevice {

    private final String deviceId;
    private final boolean hasInternet;
    //temp storage for that device
    private final Map<String , MeshPacket> heldPackets = new ConcurrentHashMap<>();




    /*
    Payer aur Payee ko transaction karte waqt internet
    ki 0% zaroorat hai. Unka kaam offline hi ho jayega
    aur unhe confirmation mil jayega. Bas transaction ko
    actual banking ledger mein update karne ke liye system
    kisi ek 'Bridge' device ke internet ka wait karta hai jo
     network mein data aage bada sake.
     */
    public VirtualDevice(String deviceId, boolean hasInternet) {
        this.deviceId = deviceId;
        this.hasInternet = hasInternet;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public boolean isHasInternet() {
        return hasInternet;
    }

    public void hold(MeshPacket packet){
        heldPackets.putIfAbsent(packet.getPacketId(), packet);
    }
    public boolean holds(String packetId){
        return heldPackets.containsKey(packetId);
    }
    public Collection<MeshPacket> getHeldPackets(){
        return heldPackets.values();
    }

    public int packetCount(){
        return heldPackets.size();
    }
}
