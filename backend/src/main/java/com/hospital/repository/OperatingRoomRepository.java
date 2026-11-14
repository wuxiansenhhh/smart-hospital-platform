package com.hospital.repository;

import com.hospital.domain.OperatingRoom;
import com.hospital.domain.enums.RoomStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OperatingRoomRepository extends JpaRepository<OperatingRoom, Long> {

    Optional<OperatingRoom> findByRoomNo(String roomNo);

    List<OperatingRoom> findAllByOrderByRoomNoAsc();

    List<OperatingRoom> findByStatus(RoomStatus status);

    List<OperatingRoom> findByStatusInOrderByRoomNoAsc(List<RoomStatus> statuses);
}
