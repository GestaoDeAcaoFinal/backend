
package com.av2.gestaodeacao.resources;

import com.av2.gestaodeacao.domains.Usuario;
import com.av2.gestaodeacao.domains.enums.Papel;
import com.av2.gestaodeacao.repositories.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class UsuarioResourceIntegrationTest {

    @Test
    void apiRejeitaTrocaDeCpfSemAlterarOsDemaisDados() throws Exception {
        Usuario alvo = criarUsuarioDeTeste();
        alvo.setCpf("52998224725");
        alvo.setTelefone("17999998888");
        usuarioRepository.saveAndFlush(alvo);
        String nome = alvo.getUsername();
        mockMvc.perform(put("/api/usuarios/{id}", alvo.getId()).with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("""
                {"username":"alterado","papel":"ADMIN","ativo":false,"cpf":"11144477735","telefone":"2133334444"}
                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("O CPF não pode ser alterado após o cadastro"));
        Usuario salvo = usuarioRepository.findById(alvo.getId()).orElseThrow();
        assertThat(salvo.getCpf()).isEqualTo("52998224725");
        assertThat(salvo.getUsername()).isEqualTo(nome);
        assertThat(salvo.getTelefone()).isEqualTo("17999998888");
        assertThat(salvo.getPapel()).isEqualTo(Papel.USER);
        assertThat(salvo.getAtivo()).isTrue();
    }

    @Test
    void apiPermiteCompletarCpfLegadoMasNaoTrocarAposPrimeiraGravacao() throws Exception {
        Usuario alvo = criarUsuarioDeTeste();
        String body = """
                {"username":"%s","papel":"USER","ativo":true,"cpf":"529.982.247-25","telefone":"17999998888"}
                """.formatted(alvo.getUsername());
        for (int i=0; i<2; i++) {
            mockMvc.perform(put("/api/usuarios/{id}", alvo.getId()).with(user("admin").roles("ADMIN"))
                    .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.cpf").value("52998224725"));
        }
        mockMvc.perform(put("/api/usuarios/{id}", alvo.getId()).with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(body.replace("529.982.247-25", "11144477735")))
                .andExpect(status().isConflict());
        assertThat(usuarioRepository.findById(alvo.getId()).orElseThrow().getCpf()).isEqualTo("52998224725");
    }


    @Test
    void telefoneUnicoRejeitaCriacaoEEdicaoMesmoComMascaraEContaInativa() throws Exception {
        Usuario existente = criarUsuarioDeTeste();
        existente.setTelefone("17999998888");
        existente.setAtivo(false);
        usuarioRepository.saveAndFlush(existente);
        String nome = novoUsername();
        String corpo = """
                {"username":"%s","password":"SenhaForte123!","papel":"USER","ativo":true,
                 "cpf":"52998224725","telefone":"(17) 99999-8888"}
                """.formatted(nome);
        mockMvc.perform(post("/api/usuarios").with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Telefone já cadastrado em outra conta"));
        assertThat(usuarioRepository.findByUsername(nome)).isEmpty();
        Usuario alvo = criarUsuarioDeTeste();
        mockMvc.perform(put("/api/usuarios/{id}", alvo.getId()).with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(corpo.replace("(17) 99999-8888", "17999998888")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Telefone já cadastrado em outra conta"));
        assertThat(alvo.getTelefone()).isNull();
        assertThat(alvo.getCpf()).isNull();
    }

    @Test
    void edicaoMantemProprioCpfETelefoneOuTrocaPorNumeroDisponivel() throws Exception {
        Usuario alvo = criarUsuarioDeTeste();
        alvo.setCpf("52998224725");
        alvo.setTelefone("17999998888");
        usuarioRepository.saveAndFlush(alvo);
        String corpo = """
                {"username":"%s","papel":"USER","ativo":true,
                 "cpf":"529.982.247-25","telefone":"(17) 99999-8888"}
                """.formatted(alvo.getUsername());
        mockMvc.perform(put("/api/usuarios/{id}", alvo.getId()).with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.telefone").value("17999998888"));
        mockMvc.perform(put("/api/usuarios/{id}", alvo.getId()).with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(corpo.replace("(17) 99999-8888", "(21) 3333-4444")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.telefone").value("2133334444"));
        assertThat(usuarioRepository.findById(alvo.getId()).orElseThrow().getTelefone()).isEqualTo("2133334444");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void bancoImpedeTelefoneDuplicadoSemExporNumeroNosLogs(CapturedOutput output) {
        Usuario primeiro = criarUsuarioDeTeste();
        primeiro.setTelefone("17999998888");
        usuarioRepository.saveAndFlush(primeiro);
        Usuario segundo = criarUsuarioDeTeste();
        segundo.setTelefone("17999998888");
        assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> usuarioRepository.saveAndFlush(segundo)))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(output.getAll()).doesNotContain("17999998888");
    }


    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void conflitoDeCpfNoBancoNaoRegistraDadosPessoais(CapturedOutput output) {
        Usuario primeiro = criarUsuarioDeTeste();
        primeiro.setCpf("52998224725");
        primeiro.setTelefone("11999999999");
        usuarioRepository.saveAndFlush(primeiro);
        Usuario segundo = criarUsuarioDeTeste();
        segundo.setCpf("52998224725");
        segundo.setTelefone("11999999999");

        assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> usuarioRepository.saveAndFlush(segundo)))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(output.getAll()).doesNotContain("52998224725", "11999999999");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String novoUsername() {
        return "teste_" + UUID.randomUUID()
                .toString().replace("-", "");
    }

    @Test
    void exigeCpfETelefoneNoCadastroENaEdicaoDeContaLegada() throws Exception {
        String corpo = """
                {"username":"%s","password":"SenhaForte123!","papel":"USER","ativo":true}
                """.formatted(novoUsername());
        mockMvc.perform(post("/api/usuarios").with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isBadRequest());
        Usuario legado = criarUsuarioDeTeste();
        mockMvc.perform(put("/api/usuarios/{id}", legado.getId()).with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejeitaCpfInvalidoMesmoComTelefoneValido() throws Exception {
        mockMvc.perform(post("/api/usuarios").with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                        {"username":"%s","password":"SenhaForte123!","papel":"USER",
                         "cpf":"111.111.111-11","telefone":"(11) 99999-9999"}
                        """.formatted(novoUsername())))
                .andExpect(status().isBadRequest());
    }

    private Usuario criarUsuarioDeTeste() {
        Usuario usuario = new Usuario();
        usuario.setUsername(novoUsername());
        usuario.setSenha(passwordEncoder.encode("SenhaAntiga123!"));
        usuario.setPapel(Papel.USER);
        usuario.setAtivo(true);

        return usuarioRepository.saveAndFlush(usuario);
    }

    @Test
    void adminDeveCriarUsuarioComSucesso() throws Exception {
        String username = novoUsername();

        mockMvc.perform(post("/api/usuarios")
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "%s",
                                  "password": "SenhaForte123!",
                                  "cpf": "529.982.247-25", "telefone": "(11) 99999-9999", "papel": "USER"
                                }
                                """.formatted(username)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.papel").value("USER"))
                .andExpect(jsonPath("$.ativo").value(true))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.senha").doesNotExist());

        Usuario salvo = usuarioRepository.findByUsername(username).orElseThrow();
        assertThat(salvo.getCpf()).isEqualTo("52998224725");
        assertThat(salvo.getTelefone()).isEqualTo("11999999999");
    }

    @Test
    void cpfUnicoRejeitaNovoCadastroEEdicaoDeOutraConta() throws Exception {
        Usuario existente = criarUsuarioDeTeste();
        existente.setCpf("52998224725");
        usuarioRepository.saveAndFlush(existente);
        String corpo = """
                {"username":"%s","password":"SenhaForte123!","papel":"USER","ativo":true,
                 "cpf":"529.982.247-25","telefone":"(11) 99999-9999"}
                """.formatted(novoUsername());
        mockMvc.perform(post("/api/usuarios").with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("CPF já cadastrado em outra conta"));
        Usuario legado = criarUsuarioDeTeste();
        mockMvc.perform(put("/api/usuarios/{id}", legado.getId()).with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isConflict());
        assertThat(legado.getCpf()).isNull();
    }

    @Test
    void exigeTelefoneComDddValidoSemPersistir() throws Exception {
        String username = novoUsername();
        mockMvc.perform(post("/api/usuarios").with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                        {"username":"%s","password":"SenhaForte123!","papel":"USER",
                         "cpf":"52998224725","telefone":"20999999999"}
                        """.formatted(username)))
                .andExpect(status().isBadRequest());
        assertThat(usuarioRepository.findByUsername(username)).isEmpty();
    }

    @Test
        // ALTERAÇÃO 1: removido @WithMockUser
    void deveArmazenarSenhaComBCrypt() throws Exception {
        String username = novoUsername();
        String senhaOriginal = "SenhaForte123!";

        mockMvc.perform(post("/api/usuarios")
                        // ALTERAÇÃO 2: autenticação ADMIN adicionada
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "%s",
                                  "password": "%s",
                                  "cpf": "529.982.247-25", "telefone": "(11) 99999-9999", "papel": "USER"
                                }
                                """.formatted(username, senhaOriginal)))
                .andExpect(status().isCreated());

        Usuario usuario = usuarioRepository
                .findByUsername(username)
                .orElseThrow();

        assertThat(usuario.getSenha())
                .isNotEqualTo(senhaOriginal);

        assertThat(passwordEncoder.matches(
                senhaOriginal, usuario.getSenha()
        )).isTrue();
    }

    @Test
        // ALTERAÇÃO 3: removido @WithMockUser
    void respostasNaoDevemExporSenhaNemHash() throws Exception {
        Usuario usuario = criarUsuarioDeTeste();

        mockMvc.perform(get("/api/usuarios/{id}", usuario.getId())
                        // ALTERAÇÃO 4: autenticação ADMIN adicionada
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username")
                        .value(usuario.getUsername()))
                .andExpect(jsonPath("$.senha").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
        // ALTERAÇÃO 5: removido @WithMockUser
    void adminDeveListarUsuarios() throws Exception {
        Usuario usuario = criarUsuarioDeTeste();

        mockMvc.perform(get("/api/usuarios")
                        // ALTERAÇÃO 6: autenticação ADMIN adicionada
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[?(@.username == '%s')]"
                        .formatted(usuario.getUsername())).exists());
    }

    @Test
        // ALTERAÇÃO 7: removido @WithMockUser
    void adminDeveAlterarPapelESituacao() throws Exception {
        Usuario usuario = criarUsuarioDeTeste();

        mockMvc.perform(put("/api/usuarios/{id}", usuario.getId())
                        // ALTERAÇÃO 8: autenticação ADMIN adicionada
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "%s",
                                  "cpf": "529.982.247-25", "telefone": "(11) 99999-9999", "papel": "ADMIN",
                                  "ativo": false
                                }
                                """.formatted(usuario.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.papel").value("ADMIN"))
                .andExpect(jsonPath("$.ativo").value(false));

        Usuario atualizado = usuarioRepository
                .findById(usuario.getId())
                .orElseThrow();

        assertThat(atualizado.getPapel()).isEqualTo(Papel.ADMIN);
        assertThat(atualizado.getAtivo()).isFalse();
    }

    @Test
        // ALTERAÇÃO 9: removido @WithMockUser
    void adminDeveAlterarSenhaComSeguranca() throws Exception {
        Usuario usuario = criarUsuarioDeTeste();
        String hashAnterior = usuario.getSenha();

        mockMvc.perform(put("/api/usuarios/{id}/senha", usuario.getId())
                        // ALTERAÇÃO 10: autenticação ADMIN adicionada
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "password": "NovaSenha456!"
                                }
                                """))
                .andExpect(status().isNoContent());

        Usuario atualizado = usuarioRepository
                .findById(usuario.getId())
                .orElseThrow();

        assertThat(atualizado.getSenha()).isNotEqualTo(hashAnterior);

        assertThat(passwordEncoder.matches(
                "NovaSenha456!", atualizado.getSenha()
        )).isTrue();

        assertThat(passwordEncoder.matches(
                "SenhaAntiga123!", atualizado.getSenha()
        )).isFalse();
    }

    @Test
    void userNaoDeveGerenciarUsuarios() throws Exception {

        mockMvc.perform(get("/api/usuarios")
                        .with(user("aluno").roles("USER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/usuarios")
                        .with(user("aluno").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "usuario_sem_permissao",
                                  "password": "SenhaForte123!",
                                  "cpf": "529.982.247-25", "telefone": "(11) 99999-9999", "papel": "USER"
                                }
                                """))
                .andExpect(status().isForbidden());
    }
}
