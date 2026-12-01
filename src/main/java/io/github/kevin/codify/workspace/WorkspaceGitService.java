package io.github.kevin.codify.workspace;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.eclipse.jgit.api.ArchiveCommand;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.archive.TarFormat;
import org.eclipse.jgit.archive.ZipFormat;
import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.dircache.DirCache;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevTree;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.treewalk.CanonicalTreeParser;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.eclipse.jgit.treewalk.filter.PathFilter;
import org.eclipse.jgit.transport.CredentialsProvider;
import org.eclipse.jgit.transport.PushResult;
import org.eclipse.jgit.transport.RemoteRefUpdate;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 工作区 Git 服务（Sprint 0 PoC 落地，Sprint 3 快照与 Sprint 4 作业提交复用）。
 *
 * <p>基于 Eclipse JGit 7.x 在服务端完成 init / commit / status / diff / reset / 归档 / 推送
 * 全链路，无需宿主机安装 git 客户端：
 * <ul>
 *   <li>每个工作区目录内嵌 .git 仓库（文件 API 与预览域均隐藏点文件，作业不可见）；</li>
 *   <li>快照 = 一次 commit（FR-04-01/02/03），回滚 = reset --hard（FR-04-05）；</li>
 *   <li>课程仓库 = 每课程一个 bare 仓库（/srv/git/course-{id}.git），提交时按
 *       分支 refs/heads/a{作业}-u{用户} 推送（FR-05-02）。</li>
 * </ul>
 */
@Slf4j
@Service
public class WorkspaceGitService {

    /** 提交作者标识（服务端统一身份）。 */
    private static final String COMMITTER_NAME = "codify-server";
    private static final String COMMITTER_EMAIL = "codify@campus.lab";

    static {
        // 注册归档格式（非 OSGi 环境需手动注册，zip 用于快照归档与作业下载）
        ArchiveCommand.registerFormat("zip", new ZipFormat());
        ArchiveCommand.registerFormat("tar", new TarFormat());
    }

    /** 一次 commit 的结果信息。 */
    public record CommitResult(String commitId, int changedFiles, int totalFiles, long totalBytes) {
    }

    /** 工作区文件清单条目（提交单完整文件清单，FR-05-03）。 */
    public record TreeFile(String path, long size) {
    }

    // ===================== 仓库初始化（FR-05-02 前置：课程模板同步为首个提交） =====================

    /** 确保工作区已内嵌 git 仓库；空仓库则提交全部现有文件作为初始提交。 */
    public void ensureRepo(Path workTree) throws IOException, GitAPIException {
        if (!Files.isDirectory(workTree.resolve(".git"))) {
            try (Git git = Git.init().setDirectory(workTree.toFile()).call()) {
                log.info("工作区仓库已初始化：{}", workTree);
            }
        }
        try (Git git = Git.open(workTree.toFile())) {
            if (HEAD(git) == null) {
                commitAll(workTree, "初始提交：课程模板");
            }
        }
    }

    // ===================== 状态与提交（FR-04-01 / FR-04-02 / FR-04-03） =====================

    /** 是否存在未提交变更（自动快照调度依据，避免空提交）。 */
    public boolean hasUncommittedChanges(Path workTree) throws IOException, GitAPIException {
        try (Git git = Git.open(workTree.toFile())) {
            return git.status().call().hasUncommittedChanges();
        }
    }

    /**
     * 当前 HEAD commit id；空仓库（无任何提交）返回 null。
     * 课程仓库同步用它判断"无提交需先做初始提交"。
     */
    public String headCommitId(Path workTree) throws IOException {
        try (Git git = Git.open(workTree.toFile())) {
            return HEAD(git) == null ? null : HEAD(git).getName();
        }
    }

    /**
     * 提交工作区全部变更。
     *
     * <p>无变更时复用 HEAD commit（命名快照仍生成元数据行，指向当前状态）。
     *
     * @return commit 信息（changedFiles=0 表示复用 HEAD）
     */
    public CommitResult commitAll(Path workTree, String message) throws IOException, GitAPIException {
        try (Git git = Git.open(workTree.toFile())) {
            RevCommit before = HEAD(git);
            // status 覆盖新增/修改/删除（hasUncommittedChanges 含 removed 文件）
            if (!git.status().call().hasUncommittedChanges() && before != null) {
                return new CommitResult(before.getName(), 0,
                        countFiles(git, before), treeBytes(git, before.getTree()));
            }
            git.add().addFilepattern(".").call();
            // add -u：登记已跟踪文件的删除（add . 不覆盖删除）
            git.add().addFilepattern(".").setUpdate(true).call();
            RevCommit commit = commit(git, message);
            int changed = before == null
                    ? countFiles(git, commit)
                    : diffCommits(git, before.getId(), commit.getId()).size();
            return new CommitResult(commit.getName(), changed,
                    countFiles(git, commit), treeBytes(git, commit.getTree()));
        }
    }

    /** 统一服务端身份提交。 */
    public RevCommit commit(Git git, String message) throws GitAPIException {
        PersonIdent ident = new PersonIdent(COMMITTER_NAME, COMMITTER_EMAIL);
        return git.commit().setMessage(message).setAuthor(ident).setCommitter(ident).setSign(false).call();
    }

    // ===================== 历史与差异（FR-04-04） =====================

    /** 当前 HEAD commit（空仓库返回 null）。 */
    public RevCommit HEAD(Git git) throws IOException {
        try (Repository repo = git.getRepository()) {
            ObjectId head = repo.resolve("HEAD");
            if (head == null) {
                return null;
            }
            try (RevWalk walk = new RevWalk(repo)) {
                return walk.parseCommit(head);
            }
        }
    }

    /** 两个对象 ID 之间的文件级差异（FR-04-04 / FR-06-02 数据源）。 */
    public List<DiffEntry> diffCommits(Git git, ObjectId oldId, ObjectId newId)
            throws IOException, GitAPIException {
        try (Repository repo = git.getRepository()) {
            org.eclipse.jgit.api.DiffCommand diff = git.diff();
            diff.setOldTree(prepareTreeParser(repo, oldId));
            diff.setNewTree(prepareTreeParser(repo, newId));
            return diff.call();
        }
    }

    // ===================== 回滚（FR-04-05） =====================

    /** reset --hard：工作区与指定 commit 完全一致（含删除多余文件）。 */
    public void resetHard(Path workTree, String commitId) throws IOException, GitAPIException {
        try (Git git = Git.open(workTree.toFile())) {
            git.reset().setMode(org.eclipse.jgit.api.ResetCommand.ResetType.HARD)
                    .setRef(commitId).call();
        }
    }

    // ===================== 树读取（提交单文件清单 / 冻结页面复现 / diff 内容） =====================

    /** commit 树的完整文件清单（FR-05-03）。 */
    public List<TreeFile> listFiles(Git git, RevCommit commit) throws IOException {
        List<TreeFile> files = new ArrayList<>();
        try (Repository repo = git.getRepository(); TreeWalk walk = new TreeWalk(repo)) {
            walk.addTree(commit.getTree());
            walk.setRecursive(true);
            while (walk.next()) {
                if (walk.isSubtree()) {
                    continue;
                }
                long size = repo.newObjectReader().getObjectSize(walk.getObjectId(0), org.eclipse.jgit.lib.Constants.OBJ_BLOB);
                files.add(new TreeFile(walk.getPathString(), size));
            }
        }
        return files;
    }

    /** 读取 commit 树中的单个文件（快照内容回看 / 冻结页面）。 */
    public byte[] readFileAt(Git git, RevCommit commit, String path) throws IOException {
        try (Repository repo = git.getRepository();
             TreeWalk walk = TreeWalk.forPath(repo, path, commit.getTree())) {
            if (walk == null || walk.isSubtree()) {
                return null;
            }
            return repo.newObjectReader().open(walk.getObjectId(0)).getBytes();
        }
    }

    private int countFiles(Git git, RevCommit commit) throws IOException {
        return listFiles(git, commit).size();
    }

    private long treeBytes(Git git, RevTree tree) throws IOException {
        try (Repository repo = git.getRepository()) {
            long total = 0;
            try (TreeWalk walk = new TreeWalk(repo)) {
                walk.addTree(tree);
                walk.setRecursive(true);
                while (walk.next()) {
                    if (!walk.isSubtree()) {
                        total += repo.newObjectReader().getObjectSize(walk.getObjectId(0), org.eclipse.jgit.lib.Constants.OBJ_BLOB);
                    }
                }
            }
            return total;
        }
    }

    // ===================== 课程仓库推送（FR-05-02） =====================

    /** 课程 bare 仓库目录：{base}/course-{courseId}.git。 */
    public Path courseRepoPath(Path gitBaseDir, Long courseId) {
        return gitBaseDir.resolve("course-" + courseId + ".git");
    }

    /** 确保课程 bare 仓库存在（幂等）。 */
    public void ensureCourseBareRepo(Path gitBaseDir, Long courseId) throws IOException, GitAPIException {
        Path repoPath = courseRepoPath(gitBaseDir, courseId);
        if (Files.isDirectory(repoPath)) {
            return;
        }
        Files.createDirectories(repoPath.toAbsolutePath().getParent());
        try (Git git = Git.init().setBare(true).setDirectory(repoPath.toFile()).call()) {
            log.info("课程仓库已初始化：{}", repoPath);
        }
    }

    /**
     * 将工作区指定 commit 推送到课程仓库分支 refs/heads/{branch}（FR-05-02）。
     *
     * @return 推送后的远端分支名（供 Gitea 网页端浏览 / 教师核对）
     */
    public String pushToCourseRepo(Path workTree, Path courseRepoPath, String branch,
                                   String commitId)
            throws IOException, GitAPIException {
        try (Git git = Git.open(workTree.toFile())) {
            String uri = courseRepoPath.toAbsolutePath().toUri().toString();
            requireSuccessfulPush(git.push().setRemote(uri)
                    .setRefSpecs(new org.eclipse.jgit.transport.RefSpec(
                            commitId + ":refs/heads/" + branch))
                    .call());
            return branch;
        }
    }

    /** 将指定 commit 推送到 HTTP 远端；凭证仅存在于本次推送调用。 */
    public void pushCommitToRemote(Path workTree, String remoteUri, String branch,
                                   String commitId, CredentialsProvider credentials)
            throws IOException, GitAPIException {
        try (Git git = Git.open(workTree.toFile())) {
            requireSuccessfulPush(git.push().setRemote(remoteUri).setCredentialsProvider(credentials)
                    .setRefSpecs(new org.eclipse.jgit.transport.RefSpec(
                            commitId + ":refs/heads/" + branch))
                    .call());
        }
    }

    private void requireSuccessfulPush(Iterable<PushResult> results) throws IOException {
        for (PushResult result : results) {
            for (RemoteRefUpdate update : result.getRemoteUpdates()) {
                if (update.getStatus() != RemoteRefUpdate.Status.OK
                        && update.getStatus() != RemoteRefUpdate.Status.UP_TO_DATE) {
                    throw new IOException("Git 推送被拒绝：" + update.getStatus());
                }
            }
        }
    }

    /** 当前分支名（JGit init 默认 master）。 */
    public String currentBranch(Git git) throws IOException {
        String branch = git.getRepository().getFullBranch();
        return branch == null ? "master" : branch.replace("refs/heads/", "");
    }

    /** 确保工作区 checkout 在 master 分支（init 默认即 master，此处兜底幂等）。 */
    public void ensureBranch(Path workTree, String branch) throws IOException, GitAPIException {
        try (Git git = Git.open(workTree.toFile())) {
            if (!branch.equals(currentBranch(git))) {
                git.branchCreate().setName(branch).setForce(true)
                        .setStartPoint(currentBranch(git)).call();
            }
        }
    }

    // ===================== Sprint 0 PoC（保留：WorkspaceGitServicePocTest） =====================

    /**
     * PoC 入口：在一个临时目录上跑通「init → 写文件 → add → commit → tag → log → diff → archive」。
     */
    public List<String> runPocChain(Path baseDir) throws IOException, GitAPIException {
        List<String> steps = new ArrayList<>();
        Path workTree = baseDir.resolve("poc-" + UUID.randomUUID());
        Files.createDirectories(workTree);

        try (Git git = Git.init().setDirectory(workTree.toFile()).call()) {
            steps.add("init: " + git.getRepository().getDirectory());

            write(workTree, "index.html", "<h1>hello codify</h1>");
            write(workTree, "css/style.css", "body{margin:0}");
            git.add().addFilepattern(".").call();
            RevCommit c1 = commit(git, "第一次提交：模板初始化");
            steps.add("commit1: " + c1.getName());

            write(workTree, "index.html", "<h1>hello codify v2</h1>");
            git.add().addFilepattern(".").call();
            RevCommit c2 = commit(git, "第二次提交：修改标题");
            steps.add("commit2: " + c2.getName());

            git.tag().setName("v1").setObjectId(c1).call();
            steps.add("tag: v1 -> " + git.getRepository().exactRef("refs/tags/v1").getObjectId().name());

            List<RevCommit> log = new ArrayList<>();
            git.log().call().forEach(log::add);
            steps.add("log: " + log.size() + " commits");

            List<DiffEntry> diffs = diffCommits(git, c1.getId(), c2.getId());
            steps.add("diff: " + diffs.size() + " changed files");

            Path archive = baseDir.resolve("poc-archive.zip");
            try (OutputStream out = Files.newOutputStream(archive)) {
                git.archive().setTree(c2).setFormat("zip").setOutputStream(out).call();
            }
            steps.add("archive: " + Files.size(archive) + " bytes -> " + archive.getFileName());
        }
        return steps;
    }

    private org.eclipse.jgit.treewalk.AbstractTreeIterator prepareTreeParser(Repository repo, ObjectId objectId)
            throws IOException {
        try (RevWalk walk = new RevWalk(repo);
             var reader = repo.newObjectReader()) {
            RevCommit commit = walk.parseCommit(objectId);
            ObjectId treeId = commit.getTree().getId();
            CanonicalTreeParser parser = new CanonicalTreeParser();
            parser.reset(reader, treeId);
            return parser;
        }
    }

    private void write(Path workTree, String relative, String content) throws IOException {
        Path target = workTree.resolve(relative);
        Files.createDirectories(target.getParent());
        Files.writeString(target, content, StandardCharsets.UTF_8);
    }
}
