package org.bukkit.craftbukkit.v1_7_R4.inventory;

import org.apache.commons.lang.Validate;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftHumanEntity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.InventoryHolder;

import java.util.ArrayList;
import java.util.List;


public class CraftInventoryCustom extends CraftInventory {
    public CraftInventoryCustom(InventoryHolder owner, InventoryType type) {
        super(new MinecraftInventory(owner, type));
    }

    public CraftInventoryCustom(InventoryHolder owner, InventoryType type, String title) {
        super(new MinecraftInventory(owner, type, title));
    }

    public CraftInventoryCustom(InventoryHolder owner, int size) {
        super(new MinecraftInventory(owner, size));
    }

    public CraftInventoryCustom(InventoryHolder owner, int size, String title) {
        super(new MinecraftInventory(owner, size, title));
    }

    static class MinecraftInventory implements net.minecraft.inventory.IInventory {
        private final net.minecraft.inventory.IInventory delegate;
        private final List<HumanEntity> viewers;
        private final InventoryHolder owner;
        private InventoryType type;

        // HaswellCore - wrap a real modded IInventory (#445): delegate all calls so mod inventories work
        public MinecraftInventory(InventoryHolder owner, net.minecraft.inventory.IInventory delegate, InventoryType type) {
            this.owner = owner;
            this.delegate = delegate;
            this.viewers = new ArrayList<HumanEntity>();
            this.type = type;
        }

        public MinecraftInventory(InventoryHolder owner, InventoryType type) {
            this(owner, new net.minecraft.inventory.IInventory() {
                private final net.minecraft.item.ItemStack[] items;
                {
                    items = new net.minecraft.item.ItemStack[type.getDefaultSize()];
                }
                public int getSizeInventory() { return items.length; }
                public net.minecraft.item.ItemStack getStackInSlot(int i) { return items[i]; }
                public net.minecraft.item.ItemStack decrStackSize(int i, int j) {
                    net.minecraft.item.ItemStack stack = items[i];
                    if (stack == null) return null;
                    if (stack.stackSize <= j) { items[i] = null; return stack; }
                    net.minecraft.item.ItemStack result = CraftItemStack.copyNMSStack(stack, j);
                    stack.stackSize -= j;
                    return result;
                }
                public net.minecraft.item.ItemStack getStackInSlotOnClosing(int i) {
                    net.minecraft.item.ItemStack stack = items[i];
                    if (stack == null) return null;
                    if (stack.stackSize <= 1) { items[i] = null; return stack; }
                    net.minecraft.item.ItemStack result = CraftItemStack.copyNMSStack(stack, 1);
                    stack.stackSize -= 1;
                    return result;
                }
                public void setInventorySlotContents(int i, net.minecraft.item.ItemStack itemstack) {
                    items[i] = itemstack;
                }
                public String getInventoryName() { return type.getDefaultTitle(); }
                public int getInventoryStackLimit() { return MAX_STACK; }
                public boolean isUseableByPlayer(net.minecraft.entity.player.EntityPlayer entityhuman) { return true; }
                public net.minecraft.item.ItemStack[] getContents() { return items; }
                public boolean hasCustomInventoryName() { return false; }
                public void markDirty() {}
                public void closeInventory() {}
                public void openInventory() {}
                public boolean isItemValidForSlot(int i, net.minecraft.item.ItemStack itemstack) { return true; }
                public void setMaxStackSize(int size) { }
                public InventoryHolder getOwner() { return owner; }
                public java.util.List<HumanEntity> getViewers() { return new java.util.ArrayList<HumanEntity>(); }
                public void onOpen(CraftHumanEntity who) { }
                public void onClose(CraftHumanEntity who) { }
            }, type);
        }

        public MinecraftInventory(InventoryHolder owner, InventoryType type, String title) {
            this(owner, type);
        }

        public MinecraftInventory(InventoryHolder owner, int size) {
            this(owner, InventoryType.CHEST);
        }

        public MinecraftInventory(InventoryHolder owner, int size, String title) {
            this(owner, InventoryType.CHEST);
        }

        public int getSizeInventory() {
            return delegate.getSizeInventory();
        }

        public net.minecraft.item.ItemStack getStackInSlot(int i) {
            return delegate.getStackInSlot(i);
        }

        public net.minecraft.item.ItemStack decrStackSize(int i, int j) {
            return delegate.decrStackSize(i, j);
        }

        public net.minecraft.item.ItemStack getStackInSlotOnClosing(int i) {
            return delegate.getStackInSlotOnClosing(i);
        }

        public void setInventorySlotContents(int i, net.minecraft.item.ItemStack itemstack) {
            delegate.setInventorySlotContents(i, itemstack);
        }

        public String getInventoryName() {
            return delegate.getInventoryName();
        }

        public int getInventoryStackLimit() {
            return delegate.getInventoryStackLimit();
        }

        public void setMaxStackSize(int size) {
            delegate.setMaxStackSize(size);
        }

        public void markDirty() {
            delegate.markDirty();
        }

        public boolean isUseableByPlayer(net.minecraft.entity.player.EntityPlayer entityhuman) {
            return delegate.isUseableByPlayer(entityhuman);
        }

        public net.minecraft.item.ItemStack[] getContents() {
            return delegate.getContents();
        }

        public void onOpen(CraftHumanEntity who) {
            viewers.add(who);
        }

        public void onClose(CraftHumanEntity who) {
            viewers.remove(who);
        }

        public List<HumanEntity> getViewers() {
            return viewers;
        }

        public InventoryType getType() {
            return type;
        }

        public void closeInventory() {
            delegate.closeInventory();
        }

        public InventoryHolder getOwner() {
            return owner;
        }

        public void openInventory() {
            delegate.openInventory();
        }

        public boolean hasCustomInventoryName() {
            return delegate.hasCustomInventoryName();
        }

        public boolean isItemValidForSlot(int i, net.minecraft.item.ItemStack itemstack) {
            return delegate.isItemValidForSlot(i, itemstack);
        }
    }
}
