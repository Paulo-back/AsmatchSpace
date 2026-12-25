package com.projeto.AsmatchSpace.app.Domain.Lembrete;

import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.Cliente;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Objects;

@Entity
@Table(name = "lembrete_templates")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
public class LembreteTemplate {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String titulo;
    private LocalTime horario;
    private LocalDate dataInicio;
    private LocalDate dataFim;

    @Enumerated(EnumType.STRING)
    private TipoRecorrencia tipoRecorrencia = TipoRecorrencia.NENHUMA;

    // "1,3,5" = seg, qua, sex (DayOfWeek values)
    private String diasSemana;

    @ManyToOne
    @JoinColumn(name = "cliente_id")
    private Cliente cliente;

    public LembreteTemplate(DadosCadastroLembreteTemplate dados, Cliente cliente) {
        this.titulo          = dados.titulo();
        this.horario         = dados.horario();
        this.dataInicio      = dados.dataInicio();
        this.dataFim         = dados.dataFim();
        this.tipoRecorrencia = dados.tipoRecorrencia() != null
                ? dados.tipoRecorrencia() : TipoRecorrencia.NENHUMA;
        this.diasSemana      = dados.diasSemana();
        this.cliente         = cliente;
    }

    public void atualizar(DadosAtualizarLembreteTemplate dados, LocalDate hoje) {
        TipoRecorrencia tipoAnterior = tipoRecorrencia;
        String diasAnteriores = diasSemana;
        boolean estavaEncerrado = dataFim != null && dataFim.isBefore(hoje);

        if (dados.titulo()          != null) this.titulo          = dados.titulo();
        if (dados.horario()         != null) this.horario         = dados.horario();
        if (dados.dataInicio()      != null) this.dataInicio      = dados.dataInicio();
        if (dados.dataFim()         != null) this.dataFim         = dados.dataFim();
        if (dados.tipoRecorrencia() != null) this.tipoRecorrencia = dados.tipoRecorrencia();
        if (dados.diasSemana()      != null) this.diasSemana      = dados.diasSemana();
        if (Boolean.TRUE.equals(dados.removerDataFim())) this.dataFim = null;

        boolean mudouTipo = tipoRecorrencia != tipoAnterior;
        if (mudouTipo && tipoRecorrencia == TipoRecorrencia.NENHUMA) this.dataFim = null;

        // A nova regra nao vale para tras: criaria pendencias em dias que ja passaram
        boolean mudouRepeticao = mudouTipo
                || (tipoRecorrencia == TipoRecorrencia.SEMANAL && !Objects.equals(diasSemana, diasAnteriores))
                || (tipoRecorrencia != TipoRecorrencia.NENHUMA && estavaEncerrado
                    && (dataFim == null || !dataFim.isBefore(hoje)));
        if (mudouRepeticao && dataInicio.isBefore(hoje)) this.dataInicio = hoje;
    }

    /** O motivo de o lembrete não aparecer em dia nenhum, ou null se ele aparece. */
    public String motivoParaNuncaAparecer() {
        if (tipoRecorrencia == TipoRecorrencia.SEMANAL
                && (diasSemana == null || !diasSemana.matches(".*[1-7].*")))
            return "Escolha ao menos um dia da semana.";
        if (dataFim != null && dataFim.isBefore(dataInicio))
            return "A data final já passou ou é anterior ao início. Escolha outra.";
        if (!apareceNaPrimeiraSemana())
            return "Nenhum dos dias escolhidos cai entre o início e a data final. Mude os dias ou as datas.";
        return null;
    }

    /** Em 7 dias cabem todos os dias da semana: se nenhum serve, os seguintes também não. */
    private boolean apareceNaPrimeiraSemana() {
        return dataInicio.datesUntil(dataInicio.plusDays(7)).anyMatch(this::ativoEm);
    }

    public boolean ativoEm(LocalDate data) {
        if (data.isBefore(dataInicio)) return false;
        if (dataFim != null && data.isAfter(dataFim)) return false;
        return switch (tipoRecorrencia) {
            case NENHUMA  -> data.isEqual(dataInicio);
            case DIARIA   -> true;
            case SEMANAL  -> diasSemana != null &&
                    diasSemana.contains(String.valueOf(data.getDayOfWeek().getValue()));
        };
    }
}
