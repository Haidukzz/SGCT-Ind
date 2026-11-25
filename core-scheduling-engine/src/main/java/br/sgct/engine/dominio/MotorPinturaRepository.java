package br.sgct.engine.dominio;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface MotorPinturaRepository extends JpaRepository<MotorPintura, String> {

    List<MotorPintura> findByStatusIn(Collection<StatusMotor> status);

    List<MotorPintura> findTop200ByStatusOrderByDataEntregaAsc(StatusMotor status);

    long countByStatus(StatusMotor status);

    long countByStatusAndNoPrazoTrue(StatusMotor status);
}
