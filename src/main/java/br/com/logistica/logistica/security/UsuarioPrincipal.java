package br.com.logistica.logistica.security;

import br.com.logistica.logistica.model.enums.PerfilUsuario;

/** Usuário da logística autenticado na requisição atual. */
public record UsuarioPrincipal(Long usuarioId, Long sessaoId, String nome, PerfilUsuario perfil) { }
