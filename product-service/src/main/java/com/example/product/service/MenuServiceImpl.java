package com.example.product.service;

import com.example.product.dto.AdminMenuRequestDto;
import com.example.product.dto.MenuDetailDto;
import com.example.product.model.*;
import com.example.product.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MenuServiceImpl implements MenuService {

    private final MenuRepository menuRepository;
    private final NutritionRepository nutritionRepository;
    private final RecipeRepository recipeRepository;
    private final MenuOptionRepository menuOptionRepository;
    private final OptionMasterRepository optionMasterRepository;

    @Override
    public List<Menu> getAllMenus() {
        return menuRepository.findAll();
    }

    @Override
    public MenuDetailDto getMenuDetail(String menuCode) {

        Menu menu = menuRepository.findById(menuCode)
                .orElseThrow(() -> new IllegalArgumentException("메뉴를 찾을 수 없습니다: " + menuCode));

        Nutrition nutrition = nutritionRepository.findById(menuCode).orElse(null);
        List<Recipe> recipeList = recipeRepository.findByMenuCode(menuCode);

        // menu_option 에서 옵션 그룹 가져오기
        List<MenuOption> menuOptions = menuOptionRepository.findByMenuCode(menuCode);
        List<String> optionGroupNames = menuOptions.stream()
                .map(MenuOption::getOptionGroupName)
                .distinct()
                .collect(Collectors.toList());

        // 옵션 그룹 기반 옵션 조회
        List<OptionMaster> optionList =
                optionGroupNames.isEmpty() ?
                        Collections.emptyList() :
                        optionMasterRepository.findByOptionGroupNames(optionGroupNames);

        // DTO 매핑
        return MenuDetailDto.builder()
                .menuCode(menu.getMenuCode())
                .menuName(menu.getMenuName())
                .category(menu.getCategory())
                .basePrice(menu.getBasePrice())
                .baseVolume(menu.getBaseVolume())
                .allergyInfo(menu.getAllergyInfo())
                .description(menu.getDescription())
                .createTime(menu.getCreateTime())

                .nutrition(nutrition != null ? MenuDetailDto.NutritionDto.builder()
                        .calories(nutrition.getCalories())
                        .sodium(nutrition.getSodium())
                        .carbs(nutrition.getCarbs())
                        .sugars(nutrition.getSugars())
                        .protein(nutrition.getProtein())
                        .fat(nutrition.getFat())
                        .saturatedFat(nutrition.getSaturatedFat())
                        .caffeine(nutrition.getCaffeine())
                        .build() : null)

                .recipeList(recipeList.stream()
                        .map(r -> MenuDetailDto.RecipeDto.builder()
                                .ingredientName(r.getMaterialMaster().getIngredientName())
                                .ingredientCategory(r.getIngredientCategory())
                                .requiredQuantity(r.getRequiredQuantity())
                                .unit(r.getUnit())
                                .build())
                        .collect(Collectors.toList()))

                .optionList(optionList.stream()
                        .map(o -> MenuDetailDto.OptionDto.builder()
                                .optionId(o.getOptionId())
                                .optionGroupName(o.getOptionGroupName())
                                .optionName(o.getOptionName())
                                .defaultPrice(o.getDefaultPrice())
                                .build())
                        .collect(Collectors.toList()))
                .build();
    }


    @Override
    public Menu createMenu(AdminMenuRequestDto dto) {

        // 메뉴 엔티티 생성
        Menu menu = Menu.builder()
                .menuCode(dto.getMenuCode())
                .menuName(dto.getMenuName())
                .category(dto.getCategory())
                .basePrice(dto.getBasePrice())
                .baseVolume(dto.getBaseVolume())
                .allergyInfo(dto.getAllergyInfo())
                .description(dto.getDescription())
                .createTime(dto.getCreateTime())
                .build();

        // 1) menu insert
        menuRepository.save(menu);

        // 2) nutrition insert
        if (dto.getNutrition() != null) {
            AdminMenuRequestDto.NutritionDto n = dto.getNutrition();
            Nutrition nutrition = Nutrition.builder()
                    .menuCode(dto.getMenuCode())
                    .calories(n.getCalories())
                    .sodium(n.getSodium())
                    .carbs(n.getCarbs())
                    .sugars(n.getSugars())
                    .protein(n.getProtein())
                    .fat(n.getFat())
                    .saturatedFat(n.getSaturatedFat())
                    .caffeine(n.getCaffeine())
                    .build();
            nutritionRepository.save(nutrition);
        }

        // 3) recipe insert
        if (dto.getRecipeList() != null) {
            dto.getRecipeList().forEach(r -> {
                Recipe recipe = Recipe.builder()
                        .menuCode(dto.getMenuCode())
                        .ingredientCategory(r.getIngredientCategory())
                        .requiredQuantity(r.getRequiredQuantity())
                        .unit(r.getUnit())
                        .materialMaster(null) // ★ 실제 구현 시 material_master 조회해서 넣어야 함
                        .build();
                recipeRepository.save(recipe);
            });
        }

        return menu;
    }

    /**
     * 4. 관리자용: 메뉴 수정
     * Menu + Nutrition + Recipe (전체 Update)
     */
    @Override
    public Menu updateMenu(String menuCode, AdminMenuRequestDto dto) {

        Menu existing = menuRepository.findById(menuCode)
                .orElseThrow(() -> new IllegalArgumentException("메뉴를 찾을 수 없습니다: " + menuCode));

        existing.setMenuName(dto.getMenuName());
        existing.setCategory(dto.getCategory());
        existing.setBasePrice(dto.getBasePrice());
        existing.setBaseVolume(dto.getBaseVolume());
        existing.setAllergyInfo(dto.getAllergyInfo());
        existing.setDescription(dto.getDescription());
        existing.setCreateTime(dto.getCreateTime());

        menuRepository.save(existing);

        // nutrition update
        if (dto.getNutrition() != null) {
            AdminMenuRequestDto.NutritionDto n = dto.getNutrition();

            Nutrition nutrition = nutritionRepository.findById(menuCode)
                    .orElse(new Nutrition(menuCode));

            nutrition.setCalories(n.getCalories());
            nutrition.setSodium(n.getSodium());
            nutrition.setCarbs(n.getCarbs());
            nutrition.setSugars(n.getSugars());
            nutrition.setProtein(n.getProtein());
            nutrition.setFat(n.getFat());
            nutrition.setSaturatedFat(n.getSaturatedFat());
            nutrition.setCaffeine(n.getCaffeine());

            nutritionRepository.save(nutrition);
        }

        // recipe update (delete → insert)
        recipeRepository.deleteByMenuCode(menuCode);

        if (dto.getRecipeList() != null) {
            dto.getRecipeList().forEach(r -> {
                Recipe recipe = Recipe.builder()
                        .menuCode(menuCode)
                        .ingredientCategory(r.getIngredientCategory())
                        .requiredQuantity(r.getRequiredQuantity())
                        .unit(r.getUnit())
                        .materialMaster(null) // ★ material_master lookup 필요
                        .build();
                recipeRepository.save(recipe);
            });
        }

        return existing;
    }

    @Override
    public void deleteMenu(String menuCode) {

        recipeRepository.deleteByMenuCode(menuCode);
        nutritionRepository.deleteById(menuCode);
        menuRepository.deleteById(menuCode);
    }
}
}
