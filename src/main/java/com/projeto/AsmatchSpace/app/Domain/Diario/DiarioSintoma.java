package com.projeto.AsmatchSpace.app.Domain.Diario;

import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.Cliente;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(name = "diario_sintomas")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DiarioSintoma {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDate data;
    private LocalTime horario;
    /** Nulo nos registros antigos, em que o título foi gravado em {@code intensidade}. */
    private String titulo;
    private String intensidade;
    @Column(columnDefinition = "TEXT")
    private String descricao;

    @ManyToOne
    @JoinColumn(name = "cliente_id")
    private Cliente cliente;

    public DiarioSintoma(DadosCadastroDiario dados, Cliente cliente) {
        this.data = dados.data();
        this.horario = dados.horario();
        this.titulo = dados.titulo();
        this.intensidade = dados.intensidade();
        this.descricao = dados.descricao();
        this.cliente = cliente;
    }

    public void atualizarInformacoes(DadosAtualizarDiario dados) {
        if (dados.data() != null) this.data = dados.data();
        if (dados.horario() != null) this.horario = dados.horario();
        if (dados.titulo() != null) this.titulo = dados.titulo();
        if (dados.intensidade() != null) this.intensidade = dados.intensidade();
        if (dados.descricao() != null) this.descricao = dados.descricao();
    }
}

