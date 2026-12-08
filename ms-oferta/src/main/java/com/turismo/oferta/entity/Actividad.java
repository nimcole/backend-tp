package com.turismo.oferta.entity;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.turismo.common.enums.NivelDificultad;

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

@Entity
@Table(name = "actividad", schema = "oferta")
public class Actividad {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prestador_id", nullable = false)
    private Prestador prestador;

    @Column(name = "nombre", nullable = false)
    private String nombre;

    @Column(name = "tipo")
    private String tipo;

    @Column(name = "descripcion", length = 1000)
    private String descripcion;

    @Enumerated(EnumType.STRING)
    @Column(name = "dificultad_exigida", nullable = false)
    private NivelDificultad dificultad;

    @Column(name = "edad_minima", nullable = false)
    private Integer edadMinima;

    @Column(name = "edad_maxima")
    private Integer edadMaxima;

    @Column(name = "tope_participantes")
    private Integer topeParticipantes = 10;

    @Column(name = "temporada_inicio", nullable = false)
    private LocalDate temporadaInicio;

    @Column(name = "temporada_fin", nullable = false)
    private LocalDate temporadaFin;

    @Column(name = "max_viento_kmh", nullable = false, precision = 5, scale = 2)
    private BigDecimal maxVientoKmh;

    @Column(name = "max_prob_precipitacion", nullable = false)
    private Integer maxProbPrecipitacion;

    @Column(name = "min_temperatura_c", nullable = false, precision = 5, scale = 2)
    private BigDecimal minTemperaturaC;

    @Column(name = "max_temperatura_c", nullable = false, precision = 5, scale = 2)
    private BigDecimal maxTemperaturaC;

    @Column(name = "activa", nullable = false)
    private boolean activa = true;

    public Actividad() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Prestador getPrestador() { return prestador; }
    public void setPrestador(Prestador prestador) { this.prestador = prestador; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }

    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }

    public NivelDificultad getDificultad() { return dificultad; }
    public void setDificultad(NivelDificultad dificultad) { this.dificultad = dificultad; }

    public Integer getEdadMinima() { return edadMinima; }
    public void setEdadMinima(Integer edadMinima) { this.edadMinima = edadMinima; }

    public Integer getEdadMaxima() { return edadMaxima; }
    public void setEdadMaxima(Integer edadMaxima) { this.edadMaxima = edadMaxima; }

    public Integer getTopeParticipantes() { return topeParticipantes; }
    public void setTopeParticipantes(Integer topeParticipantes) { this.topeParticipantes = topeParticipantes; }

    public LocalDate getTemporadaInicio() { return temporadaInicio; }
    public void setTemporadaInicio(LocalDate temporadaInicio) { this.temporadaInicio = temporadaInicio; }

    public LocalDate getTemporadaFin() { return temporadaFin; }
    public void setTemporadaFin(LocalDate temporadaFin) { this.temporadaFin = temporadaFin; }

    public BigDecimal getMaxVientoKmh() { return maxVientoKmh; }
    public void setMaxVientoKmh(BigDecimal maxVientoKmh) { this.maxVientoKmh = maxVientoKmh; }

    public Integer getMaxProbPrecipitacion() { return maxProbPrecipitacion; }
    public void setMaxProbPrecipitacion(Integer maxProbPrecipitacion) { this.maxProbPrecipitacion = maxProbPrecipitacion; }

    public BigDecimal getMinTemperaturaC() { return minTemperaturaC; }
    public void setMinTemperaturaC(BigDecimal minTemperaturaC) { this.minTemperaturaC = minTemperaturaC; }

    public BigDecimal getMaxTemperaturaC() { return maxTemperaturaC; }
    public void setMaxTemperaturaC(BigDecimal maxTemperaturaC) { this.maxTemperaturaC = maxTemperaturaC; }

    public boolean isActiva() { return activa; }
    public void setActiva(boolean activa) { this.activa = activa; }
}
