package com.turismo.oferta.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.turismo.common.enums.EstadoSalida;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "salida_programada", schema = "oferta")
public class SalidaProgramada {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actividad_id", nullable = false)
    private Actividad actividad;

    @Column(name = "fecha_hora_inicio", nullable = false)
    private LocalDateTime fechaHoraInicio;

    @Column(name = "duracion_minutos", nullable = false)
    private Integer duracionMinutos;

    @Column(name = "latitud", nullable = false, precision = 9, scale = 6)
    private BigDecimal latitud;

    @Column(name = "longitud", nullable = false, precision = 9, scale = 6)
    private BigDecimal longitud;

    @Column(name = "cupo_total", nullable = false)
    private Integer cupoTotal;

    @Column(name = "cupo_disponible", nullable = false)
    private Integer cupoDisponible;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false)
    private EstadoSalida estado = EstadoSalida.PROGRAMADA;

    @Column(name = "motivo_suspension", length = 500)
    private String motivoSuspension;

    @Column(name = "fecha_ultima_evaluacion_clima")
    private LocalDateTime fechaUltimaEvaluacion;

    @Version
    @Column(name = "version")
    private Integer version;

    public SalidaProgramada() {}

    /** Helper que calcula el fin de la ventana horaria de la excursión. */
    public LocalDateTime getFechaHoraFin() {
        return fechaHoraInicio != null && duracionMinutos != null
                ? fechaHoraInicio.plusMinutes(duracionMinutos)
                : fechaHoraInicio;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Actividad getActividad() { return actividad; }
    public void setActividad(Actividad actividad) { this.actividad = actividad; }

    public LocalDateTime getFechaHoraInicio() { return fechaHoraInicio; }
    public void setFechaHoraInicio(LocalDateTime fechaHoraInicio) { this.fechaHoraInicio = fechaHoraInicio; }

    public Integer getDuracionMinutos() { return duracionMinutos; }
    public void setDuracionMinutos(Integer duracionMinutos) { this.duracionMinutos = duracionMinutos; }

    public BigDecimal getLatitud() { return latitud; }
    public void setLatitud(BigDecimal latitud) { this.latitud = latitud; }

    public BigDecimal getLongitud() { return longitud; }
    public void setLongitud(BigDecimal longitud) { this.longitud = longitud; }

    public Integer getCupoTotal() { return cupoTotal; }
    public void setCupoTotal(Integer cupoTotal) { this.cupoTotal = cupoTotal; }

    public Integer getCupoDisponible() { return cupoDisponible; }
    public void setCupoDisponible(Integer cupoDisponible) { this.cupoDisponible = cupoDisponible; }

    public EstadoSalida getEstado() { return estado; }
    public void setEstado(EstadoSalida estado) { this.estado = estado; }

    public String getMotivoSuspension() { return motivoSuspension; }
    public void setMotivoSuspension(String motivoSuspension) { this.motivoSuspension = motivoSuspension; }

    public LocalDateTime getFechaUltimaEvaluacion() { return fechaUltimaEvaluacion; }
    public void setFechaUltimaEvaluacion(LocalDateTime fechaUltimaEvaluacion) { this.fechaUltimaEvaluacion = fechaUltimaEvaluacion; }

    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }
}
