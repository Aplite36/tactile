stonecutter active "26.4"

// The sources are written for 26.4. Plain renames and changed method signatures are translated here,
// so new code can be written the 26.4 way and still build for the older versions. What really works
// differently is in the fabric.compat package. Only the way down from 26.4 is described, so leave
// 26.4 as the active version.
stonecutter parameters {
    swaps["mod_version"] = "\"${properties["mod.version"]}\";"
    swaps["minecraft"] = "\"${current.version}\";"

    constants["neoforge"] = current.project.endsWith("-neoforge")

    val never = "(?!)" to ""

    // 26.1 renamed most of the drawing code. A replaced piece of text isn't looked at again, so the rules
    // that also add parameters need the name for the version being built.
    val oldNames = current.parsed < "26.1"
    val graphics = if (oldNames) "GuiGraphics" else "GuiGraphicsExtractor"
    val drawing = mapOf(
        "extractBackground" to "renderBackground",
        "extractRenderState" to "render",
        "extractWidgetRenderState" to "renderWidget",
        "extractContents" to if (current.parsed < "1.21.11") "renderWidget" else "renderContents",
        "extractScrollbar" to "renderScrollbar",
        "extractContent" to "renderContent",
        "extractListBackground" to "renderListBackground",
        "extractListSeparators" to "renderListSeparators",
    ).mapValues { (new, old) -> if (oldNames) old else new }

    // 1.21.9 made keys and clicks objects. For 1.21.1 the fabric.compat.old package has the same classes, and
    // base classes that turn the older calls into them.
    val oldInput = current.parsed < "1.21.9"
    val old = "io.github.aplite36.tactile.fabric.compat.old"

    if (oldInput) replacements {
        string(true) {
            for (event in listOf("KeyEvent", "CharacterEvent", "MouseButtonEvent", "MouseButtonInfo", "InputWithModifiers")) {
                replace("net.minecraft.client.input.$event", "$old.$event")
            }
            replace("net.minecraft.util.Util;", "net.minecraft.Util;")
            replace("getWindow().handle()", "getWindow().getWindow()")
            replace("g.blitSprite(GuiPipeline.TEXTURED, ", "OldDraw.blitSprite(g, ")
            replace("g.blit(GuiPipeline.TEXTURED, ", "OldDraw.blit(g, ")
            replace("g.pose()", "$old.OldDraw.pose(g)")
            replace("g.nextStratum()", "$old.OldDraw.nextStratum(g)")
            replace("net.minecraft.client.gui.components.ContainerObjectSelectionList;", "$old.OldList;")
            replace("extends ContainerObjectSelectionList", "extends OldList")
            replace("import net.minecraft.client.gui.components.AbstractScrollArea;", "import $old.ScrollArea;")
            replace(".scrollAmount()", ".tactile\$scrollAmount()")
            replace(".setScrollAmount(", ".tactile\$setScrollAmount(")
            replace("mc.mouseHandler.getScaledXPos(", "$old.OldInput.scaledX(")
            replace("mc.mouseHandler.getScaledYPos(", "$old.OldInput.scaledY(")
            replace("KeyMapping.get(", "$old.OldInput.key(")
            replace("KeyMapping.Category", "String")
            replace("category.getKey().id().getNamespace().equals(\"minecraft\")", "$old.OldInput.minecraftsOwn(category.getKey())")
            for (entry in listOf("category", "cat")) replace("$entry.getKey().label()", "Component.translatable($entry.getKey())")
            replace("InputConstants.MOD_SHIFT", "org.lwjgl.glfw.GLFW.GLFW_MOD_SHIFT")
            replace("bar.getTabs()", "((TabNavigationBarAccessor) bar).tactile\$tabs()")
            replace("sound.getIdentifier()", "sound.getLocation()")
            replace(".setSelectedSlot(", ".selected = (")
            replace("onHotbarActionKeyPressed()", "onMouseMiddleClick()")
            replace("world.entity.npc.villager.", "world.entity.npc.")
            replace("world.entity.animal.equine.AbstractHorse", "world.entity.animal.horse.AbstractHorse")
            replace("world.entity.vehicle.boat.AbstractBoat", "world.entity.vehicle.Boat")
            replace("instanceof AbstractBoat", "instanceof net.minecraft.world.entity.vehicle.Boat")
            replace("world.entity.vehicle.minecart.AbstractMinecart", "world.entity.vehicle.AbstractMinecart")
            // The recipe book and its buttons
            replace("RecipeBookComponent<?>", "RecipeBookComponent")
            replace("CycleButton<Boolean>", "StateSwitchingButton")
            replace("ImageButton tactile", "StateSwitchingButton tactile")
            replace("import net.minecraft.client.gui.components.CycleButton;", "import net.minecraft.client.gui.components.StateSwitchingButton;")
            replace("import net.minecraft.client.gui.components.ImageButton;", "import net.minecraft.client.gui.components.StateSwitchingButton;")
            replace("getNumberOfVisibleRecipes()", "getNumRecipes()")
            // Only the in-game tests use these
            replace("minecraft:oak_boat", "minecraft:boat")
            replace("openFresh(mc, () -> mc.gui.setScreen(new TitleScreen()))", "openFresh(mc, new TitleScreen())")
            replace("ManageServerScreen", "EditServerScreen")
            replace("net.minecraft.client.gui.screens.dialog.DialogScreen<?>", "net.minecraft.client.gui.screens.multiplayer.ServerLinksScreen")
            replace("new ChatScreen(\"\", false)", "new ChatScreen(\"\")")
            replace("new ChatScreen(\"/\", false)", "new ChatScreen(\"/\")")
            replace("mc.getDeltaTracker()", "mc.getTimer()")
            replace("InteractionHand.MAIN_HAND, WritableBookContent.EMPTY)", "InteractionHand.MAIN_HAND)")
            replace("mc.player.input.keyPresses", "io.github.aplite36.tactile.fabric.test.old.Calls.keys(mc)")
        }
        regex(true) {
            replace("(?<=getInventory\\(\\)|\\binv)\\.getSelectedSlot\\(\\)" to ".selected", never)
            replace("\\bBundleContents\\.canItemBeInBundle\\((\\w+)\\)" to "\$1.getItem().canFitInsideContainerItems()", never)
            replace("\\bextends Screen\\b(?![.>])" to "extends $old.OldScreen", never)
            replace("\\bextends AbstractWidget\\b(?![.>])" to "extends $old.OldWidget", never)
            replace("\\bextends AbstractButton\\b(?![.>])" to "extends $old.OldButton", never)
            replace("\\bnet\\.fabricmc\\.fabric\\.api\\.client\\.gametest\\.v1\\.(context\\.|screenshot\\.)?" to "io.github.aplite36.tactile.fabric.test.old.", never)
            for ((screen, now) in listOf("mc\\.gui\\.screen\\(\\)" to "mc.screen", "s" to "s")) {
                replace("(?<![\\w.])$screen\\.(resize|keyPressed|mouseClicked|mouseReleased|mouseDragged)\\(" to "io.github.aplite36.tactile.fabric.test.old.Calls.\$1($now, ", never)
            }
            replace("\\bAbstractScrollArea\\b" to "ScrollArea", never)
            replace("\\bIdentifier\\b" to "ResourceLocation", never)
        }
    }

    if (current.parsed < "26.4") replacements {
        string(true) {
            replace("net.minecraft.client.gui.GuiPipeline", if (oldInput) "$old.OldDraw" else "net.minecraft.client.renderer.RenderPipelines")
            replace("GuiPipeline.TEXTURED", "RenderPipelines.GUI_TEXTURED")
            replace("GuiGraphicsExtractor g, Operation<Void> draw", "$graphics g, int mouseX, int mouseY, float partialTick, Operation<Void> draw")
            replace("draw.call(g);", "draw.call(g, mouseX, mouseY, partialTick);")
            // Only the in-game tests use this
            replace("KEY_RETURN, 0, 0, false)", "KEY_RETURN, 0, 0)")
            if (oldNames) replace("ScreenEvents.afterExtract(", "ScreenEvents.afterRender(")
            replace("extractScrollbar(GuiGraphicsExtractor g)", "${drawing["extractScrollbar"]}($graphics g, int mouseX, int mouseY)")
            replace("extractContent(GuiGraphicsExtractor g, boolean hovered)", "${drawing["extractContent"]}($graphics g, int mouseX, int mouseY, boolean hovered, float partialTick)")
        }
        regex(true) {
            for (name in listOf("extractBackground", "extractRenderState", "extractWidgetRenderState", "extractContents")) {
                replace("\\b$name\\(GuiGraphicsExtractor g\\)" to "${drawing[name]}($graphics g, int mouseX, int mouseY, float partialTick)", never)
                replace("\\.$name\\(g\\)" to ".${drawing[name]}(g, mouseX, mouseY, partialTick)", never)
            }
            replace("\\bw\\.isVisible\\(\\)" to "w.visible", never)
            replace("\\(\\(AbstractWidget\\) (\\w+)\\)\\.isVisible\\(\\)" to "((AbstractWidget) \$1).visible", never)
        }
    }

    if (oldNames) replacements {
        string(true) {
            // Only the in-game tests use these
            replace("BundleItem.getSelectedItemIndex(", "BundleItem.getSelectedItem(")
            replace("Minecraft.getInstance().onTextInputFocusChange(this", "io.github.aplite36.tactile.fabric.compat.GameInput.noteTextFocus(this")
        }
    }

    if (current.parsed < "26.3") replacements {
        string(true) {
            replace(".isSwinging()", ".swinging")
            replace(".getRootAdvancement()", ".getRootNode().holder()")
            replace("keyBinds.refreshKeybindLabels();", "for (var c : keyBinds.children()) if (c instanceof net.minecraft.client.gui.screens.options.controls.KeyBindsList l) l.refreshEntries();")
            // Only the in-game tests use these
            replace(", net.minecraft.client.gui.narration.NarrationTrigger.MOUSE)", ")")
            replace("net.minecraft.world.level.block.entity.SignTextSlot.values()[0]", "true")
        }
    }

    if (current.parsed < "26.2") replacements {
        string(true) {
            replace(".gui.screen()", ".screen")
            replace(".gui.setScreen(", ".setScreen(")
            replace(".gui.toastManager()", if (oldInput) ".getToasts()" else ".getToastManager()")
            replace(".gui.overlay()", ".getOverlay()")
            replace(".gui.hud.getChat()", ".gui.getChat()")
            replace(".gui.hud.getSpectatorGui()", ".gui.getSpectatorGui()")
            // Only the in-game tests use these
            replace(".getConnection().waitForChunksRender()", if (oldNames) ".getClientWorld().waitForChunksRender()" else ".getClientLevel().waitForChunksRender()")
            replace("mc.gui.hud.toggle()", "mc.options.hideGui = !mc.options.hideGui")
            replace("Items.BANNER.pick(net.minecraft.world.item.DyeColor.WHITE)", "Items.WHITE_BANNER")
            replace("Items.DYE.pick(net.minecraft.world.item.DyeColor.BLACK)", "Items.BLACK_DYE")
        }
        regex(true) {
            replace("\\b(\\w+)\\.leafComponent\\(\\)" to "io.github.aplite36.tactile.fabric.compat.FocusPaths.leaf(\$1)", never)
        }
    }

    if (oldNames) replacements {
        regex(true) {
            for ((new, old) in drawing) replace("\\b$new\\b" to old, never)
            replace("\\bGuiGraphicsExtractor\\b" to graphics, never)
            // Only the in-game tests use these
            replace("\\bmc\\.resizeGui\\(\\)" to "mc.resizeDisplay()", never)
            replace("\\bkeymapping\\.v1\\.KeyMappingHelper\\b" to "keybinding.v1.KeyBindingHelper", never)
            replace("\\bKeyMappingHelper\\.registerKeyMapping\\b" to "KeyBindingHelper.registerKeyBinding", never)
            replace("\\bhandleContainerInput\\b" to "handleInventoryMouseClick", never)
            replace("\\bContainerInput\\b" to "ClickType", never)
            replace("\\bCommandSuggestions\\.LINE_HEIGHT\\b" to "12", never)
            replace("\\bg\\.text\\(" to "g.drawString(", never)
            replace("\\bg\\.centeredText\\(" to "g.drawCenteredString(", never)
            replace("\\bg\\.outline\\(" to "g.renderOutline(", never)
            replace("\\bcreativetab\\.v1\\.FabricCreativeModeInventoryScreen\\b" to "itemgroup.v1.FabricCreativeInventoryScreen", never)
            replace("\\bFabricCreativeModeInventoryScreen\\b" to "FabricCreativeInventoryScreen", never)
            replace("\\.getSelectedTab\\(" to ".getSelectedItemGroup(", never)
            replace("\\.setSelectedTab\\((?!next)" to ".setSelectedItemGroup(", never)
            replace("\\bscrollable\\(\\)" to "scrollbarVisible()", never)
        }
    }
}
