package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.external.terraform;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Optional;

/**
 * Gerencia os diretórios de trabalho do Terraform (um por aplicação).
 *
 * O diretório base deve ficar em um volume persistente (ver docker-compose): é nele que fica o
 * terraform.tfstate, sem o qual não é possível destruir a VM depois.
 */
@Slf4j
@Component
public class TerraformDirectoryManager {

    private static final String STATE_FILE = "terraform.tfstate";

    private final File baseDir;

    public TerraformDirectoryManager(@Value("${terraform.workdir:/tmp/terraform_automa}") String workDirPath) {
        this.baseDir = new File(workDirPath);
        initializeBaseDirectory();
    }

    private void initializeBaseDirectory() {
        if (!baseDir.exists() && !baseDir.mkdirs()) {
            throw new IllegalStateException("Falha ao criar diretório base do Terraform em: " + baseDir.getAbsolutePath());
        }
        log.info("TerraformDirectoryManager inicializado. Diretório base: {}", baseDir.getAbsolutePath());
    }

    /** Cache compartilhado de providers, para não baixar o provider do Proxmox a cada aplicação. */
    public File getPluginCacheDir() {
        File dir = new File(baseDir, ".plugin-cache");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IllegalStateException("Falha ao criar cache de plugins em: " + dir.getAbsolutePath());
        }
        return dir;
    }

    public File getOrCreateWorkDir(Long applicationId) {
        File appDir = workDirFor(applicationId);
        if (!appDir.exists() && !appDir.mkdirs()) {
            throw new IllegalStateException("Falha ao criar diretório da aplicação em: " + appDir.getAbsolutePath());
        }
        return appDir;
    }

    /** Diretório da aplicação, apenas se já existir um estado do Terraform nele. */
    public Optional<File> findWorkDirWithState(Long applicationId) {
        File appDir = workDirFor(applicationId);
        return new File(appDir, STATE_FILE).isFile() ? Optional.of(appDir) : Optional.empty();
    }

    /** Escreve um arquivo legível apenas pelo dono do processo (pode conter senha da VM). */
    public void writeFile(File workDir, String fileName, String content) throws IOException {
        if (!workDir.isDirectory()) {
            throw new IOException("O caminho fornecido não é um diretório válido: " + workDir.getAbsolutePath());
        }
        Path path = workDir.toPath().resolve(fileName);
        Files.writeString(path, content, StandardCharsets.UTF_8);
        try {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException ignored) {
            // Sistema de arquivos sem permissões POSIX (ex.: Windows): segue sem restringir
        }
        log.debug("Arquivo {} gerado em {}", fileName, workDir.getAbsolutePath());
    }

    public void deleteWorkDir(File workDir) throws IOException {
        if (!workDir.exists()) {
            return;
        }
        Files.walkFileTree(workDir.toPath(), new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }
        });
        log.info("Diretório de trabalho removido: {}", workDir.getAbsolutePath());
    }

    private File workDirFor(Long applicationId) {
        return new File(baseDir, String.valueOf(applicationId));
    }
}
