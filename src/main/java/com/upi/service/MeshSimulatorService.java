package com.upi.service;

import com.upi.dto.BridgeUpload;
import com.upi.dto.GossipResult;
import com.upi.entity.MeshPacket;
import com.upi.entity.VirtualDevice;

import java.util.Collection;
import java.util.List;

/** In-memory simulation of a Bluetooth mesh of phones. */
public interface MeshSimulatorService {

    Collection<VirtualDevice> getDevices();

    void inject(String senderDeviceId, MeshPacket packet);

    /** Run one round of pairwise gossip between every device. */
    GossipResult gossipOnce();

    /** All packets currently held by devices that have internet. */
    List<BridgeUpload> collectBridgeUploads();

    void resetMesh();
}
