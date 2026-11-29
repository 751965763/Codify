package io.github.kevin.codify.web.controller;

import io.github.kevin.codify.common.R;
import io.github.kevin.codify.service.SysMenuService;
import io.github.kevin.codify.web.dto.resp.MenuNode;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 当前用户可见菜单与兼容入口。 */
@RestController
@RequestMapping("/api/menu")
@RequiredArgsConstructor
public class MenuController {

    private final SysMenuService sysMenuService;

    @GetMapping("/all")
    public R<List<MenuNode>> all() {
        return R.ok(sysMenuService.visibleTree());
    }

    @GetMapping
    public R<List<MenuNode>> index() {
        return all();
    }
}
